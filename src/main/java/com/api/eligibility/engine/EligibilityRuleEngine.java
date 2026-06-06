package com.api.eligibility.engine;

import com.api.eligibility.model.CustomerData;
import com.api.eligibility.model.rules.JourneyConfig;
import com.api.eligibility.model.rules.RuleContext;
import com.api.eligibility.model.rules.RuleResult;
import com.api.eligibility.model.response.EligibilityResponse;
import com.api.eligibility.model.response.EligibilityResponse.EligibilityStatus;
import com.api.eligibility.model.response.EligibilityResponse.PhaseResult;
import com.api.eligibility.model.response.EligibilityResponse.RuleOutcome;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Core evaluation engine.
 *
 * <p>Orchestrates the execution of all phases and rules defined in a
 * {@link JourneyConfig}, against the supplied {@link CustomerData}. The engine
 * is intentionally stateless and thread-safe; it holds no mutable state between
 * requests.
 *
 * <h2>Evaluation algorithm</h2>
 * <ol>
 *   <li>Iterate journey phases in declaration order.</li>
 *   <li>For each phase, iterate rules in declaration order.</li>
 *   <li>Build a {@link RuleContext} from {@link CustomerData} + rule parameters.</li>
 *   <li>Delegate to the matching {@link RuleEvaluator} (looked up by ruleId).</li>
 *   <li>Accumulate results; apply fail-fast / stop-on-failure settings.</li>
 *   <li>After all phases, compute the final {@link EligibilityStatus}.</li>
 * </ol>
 */
@Slf4j
@Component
public class EligibilityRuleEngine {

    /** Evaluator registry: ruleId → evaluator. Built once at startup. */
    private final Map<String, RuleEvaluator> evaluatorRegistry;

    public EligibilityRuleEngine(List<RuleEvaluator> evaluators) {
        this.evaluatorRegistry = evaluators.stream()
                .collect(Collectors.toMap(
                        RuleEvaluator::getRuleId,
                        Function.identity(),
                        (a, b) -> {
                            throw new IllegalStateException(
                                    "Duplicate RuleEvaluator for ruleId: " + a.getRuleId());
                        }
                ));
        log.info("EligibilityRuleEngine initialised with {} rule evaluator(s): {}",
                evaluatorRegistry.size(), evaluatorRegistry.keySet());
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Evaluates all phases and rules in the given journey configuration against
     * the supplied customer data.
     *
     * @param journeyConfig  the journey definition (phases + rules + settings)
     * @param customerData   the assembled customer data snapshot
     * @param correlationId  request-scoped correlation id for traceability
     * @return complete eligibility response (never null)
     */
    public EligibilityResponse evaluate(
            JourneyConfig journeyConfig,
            CustomerData customerData,
            String correlationId) {

        JourneyConfig.JourneyDefinition journey = journeyConfig.getJourney();
        JourneyConfig.JourneySettings settings = journey.getSettings();

        log.debug("[{}] Starting eligibility evaluation for customerId={} journey={}",
                correlationId, customerData.getCustomerId(), journey.getName());

        List<PhaseResult> phaseResults = new ArrayList<>();
        boolean overallEligible = true;
        boolean abortRemaining = false;

        for (JourneyConfig.PhaseDefinition phaseDef : journey.getPhases()) {

            if (abortRemaining) {
                log.debug("[{}] Skipping phase {} — earlier phase demanded stop",
                        correlationId, phaseDef.getPhase());
                break;
            }

            PhaseResult phaseResult = evaluatePhase(
                    phaseDef, customerData, settings, correlationId);
            phaseResults.add(phaseResult);

            boolean phaseHasCriticalFailure = phaseResult.getRules().stream()
                    .anyMatch(r -> r.isCritical() && r.getStatus() == RuleResult.Status.FAILED);

            if (phaseHasCriticalFailure) {
                overallEligible = false;
                if (phaseDef.isStopPhaseOnFailure() || settings.isStopOnFirstFailure()) {
                    log.debug("[{}] Phase {} had critical failure — stopping further evaluation",
                            correlationId, phaseDef.getPhase());
                    abortRemaining = true;
                }
            }
        }

        // If allowPartialSuccess, re-check: eligible only if no critical failures
        if (settings.isAllowPartialSuccess()) {
            overallEligible = phaseResults.stream()
                    .flatMap(p -> p.getRules().stream())
                    .noneMatch(r -> r.isCritical() && r.getStatus() == RuleResult.Status.FAILED);
        }

        EligibilityStatus finalStatus = overallEligible ? EligibilityStatus.ELIGIBLE : EligibilityStatus.INELIGIBLE;
        String summary = buildSummary(finalStatus, phaseResults);

        log.info("[{}] Eligibility check complete for customerId={} journey={} result={}",
                correlationId, customerData.getCustomerId(), journey.getName(), finalStatus);

        return EligibilityResponse.builder()
                .journey(journey.getName())
                .customerId(customerData.getCustomerId())
                .status(finalStatus)
                .summary(summary)
                .correlationId(correlationId)
                .checkedAt(Instant.now())
                .phases(settings.isResponseIncludeRuleDetails() ? phaseResults : null)
                .build();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private PhaseResult evaluatePhase(
            JourneyConfig.PhaseDefinition phaseDef,
            CustomerData customerData,
            JourneyConfig.JourneySettings settings,
            String correlationId) {

        List<RuleOutcome> ruleOutcomes = new ArrayList<>();
        boolean phaseStopTriggered = false;

        for (JourneyConfig.RuleDefinition ruleDef : phaseDef.getRules()) {

            if (phaseStopTriggered) {
                ruleOutcomes.add(RuleOutcome.builder()
                        .ruleId(ruleDef.getRuleId())
                        .ruleName(ruleDef.getName())
                        .status(RuleResult.Status.SKIPPED)
                        .reason("Skipped due to earlier failure in phase " + phaseDef.getPhase())
                        .critical(ruleDef.isCritical())
                        .build());
                continue;
            }

            RuleResult result = evaluateSingleRule(ruleDef, customerData, correlationId);

            RuleOutcome outcome = RuleOutcome.builder()
                    .ruleId(result.getRuleId())
                    .ruleName(result.getRuleName())
                    .status(result.getStatus())
                    .reason(result.getReason())
                    .critical(ruleDef.isCritical())
                    .build();

            ruleOutcomes.add(outcome);

            boolean isCriticalFailure = ruleDef.isCritical() && result.isFail();
            if (isCriticalFailure
                    && (phaseDef.isStopPhaseOnFailure() || settings.isStopOnFirstFailure())) {
                phaseStopTriggered = true;
            }
        }

        // Phase status = FAILED if any critical rule failed, else PASSED
        RuleResult.Status phaseStatus = ruleOutcomes.stream()
                .anyMatch(r -> r.isCritical() && r.getStatus() == RuleResult.Status.FAILED)
                ? RuleResult.Status.FAILED
                : RuleResult.Status.PASSED;

        return PhaseResult.builder()
                .phase(phaseDef.getPhase())
                .status(phaseStatus)
                .rules(ruleOutcomes)
                .build();
    }

    private RuleResult evaluateSingleRule(
            JourneyConfig.RuleDefinition ruleDef,
            CustomerData customerData,
            String correlationId) {

        RuleEvaluator evaluator = evaluatorRegistry.get(ruleDef.getRuleId());

        if (evaluator == null) {
            log.warn("[{}] No evaluator registered for ruleId={}; skipping",
                    correlationId, ruleDef.getRuleId());
            return RuleResult.skipped(ruleDef.getRuleId(), ruleDef.getName(),
                    "No evaluator registered for ruleId: " + ruleDef.getRuleId());
        }

        RuleContext context = RuleContext.builder()
                .customerId(customerData.getCustomerId())
                .customerExists(customerData.isExists())
                .customerStatus(customerData.getStatus())
                .residencyCountry(customerData.getCountryCode())
                .addressVerified(customerData.isAddressVerified())
                .hasFraudMarker(customerData.isHasFraudMarker())
                .fraudMarkerType(customerData.getFraudMarkerType())
                .onSanctionsList(customerData.isOnSanctionsList())
                .creditScore(customerData.getCreditScore())
                .debtToIncomeRatio(customerData.getDebtToIncomeRatio())
                .hasRecentBankruptcy(customerData.isHasRecentBankruptcy())
                .monthsSinceLastBankruptcy(customerData.getMonthsSinceLastBankruptcy())
                .customerAge(customerData.getAge())
                .existingProductCount(customerData.getExistingProductCount())
                .ruleParameters(ruleDef.getParameters())
                .build();

        try {
            RuleResult result = evaluator.evaluate(context);
            log.debug("[{}] Rule {} ({}) => {}",
                    correlationId, ruleDef.getRuleId(), ruleDef.getName(), result.getStatus());
            return result;
        } catch (Exception ex) {
            log.error("[{}] Exception evaluating rule {}: {}",
                    correlationId, ruleDef.getRuleId(), ex.getMessage(), ex);
            return RuleResult.skipped(ruleDef.getRuleId(), ruleDef.getName(),
                    "Rule evaluation threw an unexpected exception: " + ex.getMessage());
        }
    }

    private String buildSummary(EligibilityStatus status, List<PhaseResult> phases) {
        if (status == EligibilityStatus.ELIGIBLE) {
            return "Customer passed all eligibility checks";
        }
        List<String> failedRules = phases.stream()
                .flatMap(p -> p.getRules().stream())
                .filter(r -> r.isCritical() && r.getStatus() == RuleResult.Status.FAILED)
                .map(RuleOutcome::getRuleName)
                .toList();
        return "Customer is ineligible. Failed rules: " + String.join(", ", failedRules);
    }

    /** Exposes the registry for diagnostic/testing purposes. */
    public Map<String, RuleEvaluator> getEvaluatorRegistry() {
        return Map.copyOf(evaluatorRegistry);
    }
}
