package com.api.eligibility.model.rules;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Root model for a journey YAML configuration file.
 *
 * <p>Each journey YAML (e.g. {@code personal-loan.yml}) deserialises into this class.
 * The nested structure mirrors the YAML hierarchy exactly so that Jackson/SnakeYAML
 * can bind it without custom deserializers.
 */
@Data
@NoArgsConstructor
public class JourneyConfig {

    @JsonProperty("journey")
    private JourneyDefinition journey;

    // -------------------------------------------------------------------------
    // Nested: journey.*
    // -------------------------------------------------------------------------

    @Data
    @NoArgsConstructor
    public static class JourneyDefinition {

        /** Canonical journey identifier, e.g. PERSONAL_LOAN. Must match the path variable. */
        private String name;

        /** Human-readable name for documentation and logging. */
        private String displayName;

        /** Semantic version of this config file. Logged on startup. */
        private String version;

        private String description;

        private JourneySettings settings;

        /** Ordered list of evaluation phases. Phases run sequentially. */
        private List<PhaseDefinition> phases;
    }

    // -------------------------------------------------------------------------
    // Nested: journey.settings.*
    // -------------------------------------------------------------------------

    @Data
    @NoArgsConstructor
    public static class JourneySettings {

        /**
         * When {@code true} the engine stops processing at the first rule failure,
         * returning INELIGIBLE immediately without evaluating remaining rules.
         */
        private boolean stopOnFirstFailure = false;

        /**
         * When {@code true} the overall result can be ELIGIBLE even if some
         * non-critical rules have failed.  Non-critical failures are surfaced as warnings.
         */
        private boolean allowPartialSuccess = false;

        /** When {@code true} the response payload includes per-rule outcomes. */
        private boolean responseIncludeRuleDetails = true;
    }

    // -------------------------------------------------------------------------
    // Nested: journey.phases[*].*
    // -------------------------------------------------------------------------

    @Data
    @NoArgsConstructor
    public static class PhaseDefinition {

        /**
         * Phase identifier, e.g. IDENTITY, FRAUD.
         * Used in logging and the response breakdown.
         */
        private String phase;

        private String description;

        /**
         * When {@code true} a rule failure in this phase stops the phase immediately
         * and skips all subsequent phases.
         */
        private boolean stopPhaseOnFailure = false;

        /** Ordered list of rules belonging to this phase. */
        private List<RuleDefinition> rules;
    }

    // -------------------------------------------------------------------------
    // Nested: journey.phases[*].rules[*].*
    // -------------------------------------------------------------------------

    @Data
    @NoArgsConstructor
    public static class RuleDefinition {

        /**
         * Unique identifier used to look up the concrete {@code RuleEvaluator} bean.
         * Must match the value returned by the evaluator's {@code getRuleId()} method.
         */
        private String ruleId;

        /** Display name used in responses and logs. */
        private String name;

        private String description;

        /**
         * When {@code true} a failure marks the customer INELIGIBLE.
         * When {@code false} a failure raises a warning but does not fail eligibility
         * (only relevant when {@code allowPartialSuccess} is enabled at the journey level).
         */
        private boolean critical = true;

        /**
         * Arbitrary rule-specific parameters injected at runtime.
         * E.g. {@code minimumScore: 600}, {@code allowedCountries: [GB]}.
         */
        private Map<String, Object> parameters;
    }
}
