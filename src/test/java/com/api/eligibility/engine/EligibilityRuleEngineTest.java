package com.api.eligibility.engine;

import com.api.eligibility.engine.evaluators.RuleEvaluators;
import com.api.eligibility.model.CustomerData;
import com.api.eligibility.model.rules.JourneyConfig;
import com.api.eligibility.model.rules.RuleResult;
import com.api.eligibility.model.response.EligibilityResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link EligibilityRuleEngine}.
 *
 * <p>Tests construct minimal journey configs in-memory rather than loading YAML
 * files, so they are fast and isolated from the file system.
 */
class EligibilityRuleEngineTest {

    private EligibilityRuleEngine engine;

    @BeforeEach
    void setUp() {
        List<RuleEvaluator> evaluators = List.of(
                new RuleEvaluators.CustomerExistsEvaluator(),
                new RuleEvaluators.CustomerActiveEvaluator(),
                new RuleEvaluators.FraudCheckEvaluator(),
                new RuleEvaluators.SanctionsCheckEvaluator(),
                new RuleEvaluators.ResidencyCheckEvaluator(),
                new RuleEvaluators.CreditScoreCheckEvaluator(),
                new RuleEvaluators.AgeCheckEvaluator(),
                new RuleEvaluators.BankruptcyCheckEvaluator(),
                new RuleEvaluators.ExistingProductCheckEvaluator()
        );
        engine = new EligibilityRuleEngine(evaluators);
    }

    // -------------------------------------------------------------------------
    // Helper builders
    // -------------------------------------------------------------------------

    private CustomerData eligibleCustomer() {
        return CustomerData.builder()
                .customerId("CUST-001")
                .exists(true)
                .status("ACTIVE")
                .countryCode("GB")
                .addressVerified(true)
                .hasFraudMarker(false)
                .onSanctionsList(false)
                .creditScore(720)
                .debtToIncomeRatio(0.30)
                .hasRecentBankruptcy(false)
                .monthsSinceLastBankruptcy(-1)
                .age(35)
                .existingProductCount(0)
                .build();
    }

    private JourneyConfig minimalJourneyConfig(List<JourneyConfig.PhaseDefinition> phases) {
        JourneyConfig.JourneySettings settings = new JourneyConfig.JourneySettings();
        settings.setStopOnFirstFailure(false);
        settings.setAllowPartialSuccess(false);
        settings.setResponseIncludeRuleDetails(true);

        JourneyConfig.JourneyDefinition def = new JourneyConfig.JourneyDefinition();
        def.setName("TEST_JOURNEY");
        def.setDisplayName("Test Journey");
        def.setVersion("1.0.0");
        def.setSettings(settings);
        def.setPhases(phases);

        JourneyConfig config = new JourneyConfig();
        config.setJourney(def);
        return config;
    }

    private JourneyConfig.PhaseDefinition phase(String phaseName,
                                                  boolean stopOnFailure,
                                                  JourneyConfig.RuleDefinition... rules) {
        JourneyConfig.PhaseDefinition p = new JourneyConfig.PhaseDefinition();
        p.setPhase(phaseName);
        p.setStopPhaseOnFailure(stopOnFailure);
        p.setRules(List.of(rules));
        return p;
    }

    private JourneyConfig.RuleDefinition rule(String ruleId, boolean critical,
                                               Map<String, Object> params) {
        JourneyConfig.RuleDefinition r = new JourneyConfig.RuleDefinition();
        r.setRuleId(ruleId);
        r.setName(ruleId);
        r.setCritical(critical);
        r.setParameters(params);
        return r;
    }

    // =========================================================================
    // Tests
    // =========================================================================

    @Nested
    @DisplayName("Happy path — all rules pass")
    class HappyPath {

        @Test
        @DisplayName("Eligible customer returns ELIGIBLE status")
        void eligibleCustomerReturnsEligible() {
            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("IDENTITY", true,
                            rule("CUSTOMER_EXISTS", true, Map.of()),
                            rule("CUSTOMER_ACTIVE", true, Map.of("allowedStatuses", List.of("ACTIVE")))
                    ),
                    phase("FRAUD", false,
                            rule("FRAUD_CHECK", true, Map.of("markerTypes", List.of("FRAUD")))
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, eligibleCustomer(), "test-corr-1");

            assertThat(response.getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.ELIGIBLE);
            assertThat(response.getPhases()).hasSize(2);
        }
    }

    @Nested
    @DisplayName("Fraud check failures")
    class FraudTests {

        @Test
        @DisplayName("Customer with fraud marker returns INELIGIBLE")
        void fraudMarkerCausesIneligible() {
            CustomerData fraudCustomer = CustomerData.builder()
                    .customerId("CUST-FRAUD-001")
                    .exists(true).status("ACTIVE").countryCode("GB")
                    .hasFraudMarker(true).fraudMarkerType("FRAUD")
                    .onSanctionsList(false).creditScore(700)
                    .debtToIncomeRatio(0.25).age(30)
                    .existingProductCount(0).build();

            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("FRAUD", false,
                            rule("FRAUD_CHECK", true, Map.of("markerTypes", List.of("FRAUD")))
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, fraudCustomer, "test-corr-2");

            assertThat(response.getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
            assertThat(response.getPhases()).flatExtracting(p -> p.getRules())
                    .anyMatch(r -> r.getRuleId().equals("FRAUD_CHECK")
                            && r.getStatus() == RuleResult.Status.FAILED);
        }
    }

    @Nested
    @DisplayName("Stop-on-first-failure behaviour")
    class StopOnFirstFailure {

        @Test
        @DisplayName("Stop-on-failure skips subsequent rules after first critical failure")
        void stopOnFirstFailureSkipsRemaining() {
            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("IDENTITY", true,
                            rule("CUSTOMER_EXISTS", true, Map.of()),
                            rule("CUSTOMER_ACTIVE", true, Map.of("allowedStatuses", List.of("ACTIVE")))
                    ),
                    phase("FRAUD", false,
                            rule("FRAUD_CHECK", true, Map.of("markerTypes", List.of("FRAUD")))
                    )
            ));
            config.getJourney().getSettings().setStopOnFirstFailure(true);

            // Customer does not exist — identity phase fails
            CustomerData notFound = CustomerData.builder()
                    .customerId("CUST-NOTFOUND").exists(false).build();

            EligibilityResponse response = engine.evaluate(config, notFound, "test-corr-3");

            assertThat(response.getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
            // Only 1 phase should be present (IDENTITY stopped everything)
            assertThat(response.getPhases()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Credit score check")
    class CreditScoreTests {

        @Test
        @DisplayName("Score below minimum threshold fails")
        void lowCreditScoreFails() {
            CustomerData lowScore = CustomerData.builder()
                    .customerId("CUST-002").exists(true).status("ACTIVE").countryCode("GB")
                    .hasFraudMarker(false).onSanctionsList(false)
                    .creditScore(450).debtToIncomeRatio(0.30).age(30)
                    .existingProductCount(0).build();

            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("FINANCIAL", false,
                            rule("CREDIT_SCORE_CHECK", true, Map.of("minimumScore", 600))
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, lowScore, "test-corr-4");

            assertThat(response.getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
        }

        @Test
        @DisplayName("Unavailable credit score (-1) is skipped, not failed")
        void unavailableCreditScoreIsSkipped() {
            CustomerData noScore = CustomerData.builder()
                    .customerId("CUST-003").exists(true).status("ACTIVE").countryCode("GB")
                    .hasFraudMarker(false).onSanctionsList(false)
                    .creditScore(-1).debtToIncomeRatio(0.30).age(30)
                    .existingProductCount(0).build();

            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("FINANCIAL", false,
                            rule("CREDIT_SCORE_CHECK", true, Map.of("minimumScore", 600))
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, noScore, "test-corr-5");

            assertThat(response.getPhases()).flatExtracting(p -> p.getRules())
                    .anyMatch(r -> r.getRuleId().equals("CREDIT_SCORE_CHECK")
                            && r.getStatus() == RuleResult.Status.SKIPPED);
        }
    }

    @Nested
    @DisplayName("Age check")
    class AgeTests {

        @Test
        @DisplayName("Under-age customer fails")
        void underage() {
            CustomerData young = CustomerData.builder()
                    .customerId("CUST-YOUNG").exists(true).status("ACTIVE")
                    .countryCode("GB").hasFraudMarker(false).onSanctionsList(false)
                    .creditScore(700).debtToIncomeRatio(0.20).age(16)
                    .existingProductCount(0).build();

            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("PRODUCT", false,
                            rule("AGE_CHECK", true, Map.of("minimumAge", 18, "maximumAge", 75))
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, young, "test-corr-6");
            assertThat(response.getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
        }
    }

    @Nested
    @DisplayName("Unknown ruleId handling")
    class UnknownRuleId {

        @Test
        @DisplayName("Unknown ruleId produces SKIPPED result, not a crash")
        void unknownRuleIdIsSkipped() {
            JourneyConfig config = minimalJourneyConfig(List.of(
                    phase("CUSTOM", false,
                            rule("UNKNOWN_RULE_ID_XYZ", true, Map.of())
                    )
            ));

            EligibilityResponse response = engine.evaluate(config, eligibleCustomer(), "test-corr-7");

            assertThat(response.getPhases()).flatExtracting(p -> p.getRules())
                    .anyMatch(r -> r.getRuleId().equals("UNKNOWN_RULE_ID_XYZ")
                            && r.getStatus() == RuleResult.Status.SKIPPED);
        }
    }
}
