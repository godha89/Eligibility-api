package com.api.eligibility.model.response;

import com.api.eligibility.model.rules.RuleResult;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Top-level API response for a {@code GET /v1/eligibility/{journey}/{customerId}} request.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Eligibility check response")
public class EligibilityResponse {

    public enum EligibilityStatus {
        /** Customer passed all critical eligibility rules for this journey. */
        ELIGIBLE,
        /** Customer failed one or more critical eligibility rules. */
        INELIGIBLE,
        /**
         * The check could not be completed due to a system error.
         * Treat as INELIGIBLE but do not persist as a hard decline.
         */
        ERROR
    }

    @Schema(description = "The journey / product being checked", example = "PERSONAL_LOAN")
    private String journey;

    @Schema(description = "Customer identifier", example = "CUST-123456")
    private String customerId;

    @Schema(description = "Overall eligibility outcome")
    private EligibilityStatus status;

    @Schema(description = "Human-readable summary of the outcome")
    private String summary;

    @Schema(description = "Unique identifier for this eligibility check, useful for support queries")
    private String correlationId;

    @Schema(description = "UTC timestamp of the check")
    private Instant checkedAt;

    @Schema(description = "Breakdown of each phase and its rules (present when responseIncludeRuleDetails=true in journey config)")
    private List<PhaseResult> phases;

    @Schema(description = "Present only when status=ERROR")
    private ErrorDetail error;

    // -------------------------------------------------------------------------
    // Nested: phase breakdown
    // -------------------------------------------------------------------------

    @Data
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Result for a single evaluation phase")
    public static class PhaseResult {

        @Schema(description = "Phase identifier", example = "FRAUD")
        private String phase;

        @Schema(description = "Phase-level status")
        private RuleResult.Status status;

        @Schema(description = "Individual rule results within the phase")
        private List<RuleOutcome> rules;
    }

    // -------------------------------------------------------------------------
    // Nested: individual rule outcome
    // -------------------------------------------------------------------------

    @Data
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Outcome of a single rule evaluation")
    public static class RuleOutcome {

        @Schema(description = "Rule identifier", example = "FRAUD_CHECK")
        private String ruleId;

        @Schema(description = "Rule display name", example = "Fraud Marker Check")
        private String ruleName;

        @Schema(description = "Rule evaluation status")
        private RuleResult.Status status;

        @Schema(description = "Human-readable reason for the outcome")
        private String reason;

        @Schema(description = "Whether this was a critical rule")
        private boolean critical;
    }

    // -------------------------------------------------------------------------
    // Nested: error detail
    // -------------------------------------------------------------------------

    @Data
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Error detail when status=ERROR")
    public static class ErrorDetail {

        @Schema(description = "Error code", example = "JOURNEY_NOT_FOUND")
        private String code;

        @Schema(description = "Error message")
        private String message;
    }
}
