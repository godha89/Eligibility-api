package com.api.eligibility.model.rules;

import lombok.Builder;
import lombok.Data;

/**
 * The outcome of evaluating a single rule against a {@link RuleContext}.
 */
@Data
@Builder
public class RuleResult {

    public enum Status {
        /** Rule passed — the customer satisfies this eligibility criterion. */
        PASSED,
        /** Rule failed — the customer does not satisfy this criterion. */
        FAILED,
        /**
         * Rule could not be evaluated, e.g. due to missing data or a downstream
         * service timeout. Treated as FAILED for critical rules.
         */
        SKIPPED,
        /** Rule passed but with a non-blocking advisory message. */
        WARNING
    }

    /** The rule identifier, e.g. FRAUD_CHECK. */
    private final String ruleId;

    /** Human-readable rule name from the journey config. */
    private final String ruleName;

    /** Evaluation outcome. */
    private final Status status;

    /** Human-readable reason; mandatory for FAILED / SKIPPED / WARNING. */
    private final String reason;

    /** Phase this rule belongs to; set by the engine after evaluation. */
    private String phase;

    /** Whether this rule is flagged as critical in the journey config. */
    private boolean critical;

    // -------------------------------------------------------------------------
    // Factory helpers
    // -------------------------------------------------------------------------

    public static RuleResult passed(String ruleId, String ruleName) {
        return RuleResult.builder()
                .ruleId(ruleId)
                .ruleName(ruleName)
                .status(Status.PASSED)
                .reason("Check passed")
                .build();
    }

    public static RuleResult failed(String ruleId, String ruleName, String reason) {
        return RuleResult.builder()
                .ruleId(ruleId)
                .ruleName(ruleName)
                .status(Status.FAILED)
                .reason(reason)
                .build();
    }

    public static RuleResult skipped(String ruleId, String ruleName, String reason) {
        return RuleResult.builder()
                .ruleId(ruleId)
                .ruleName(ruleName)
                .status(Status.SKIPPED)
                .reason(reason)
                .build();
    }

    public static RuleResult warning(String ruleId, String ruleName, String reason) {
        return RuleResult.builder()
                .ruleId(ruleId)
                .ruleName(ruleName)
                .status(Status.WARNING)
                .reason(reason)
                .build();
    }

    public boolean isPass() {
        return status == Status.PASSED || status == Status.WARNING;
    }

    public boolean isFail() {
        return status == Status.FAILED || status == Status.SKIPPED;
    }
}
