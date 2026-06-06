package com.api.eligibility.model.rules;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Immutable context object passed to every {@code RuleEvaluator}.
 *
 * <p>Contains everything a rule needs: the customer data snapshot fetched once
 * at the start of the eligibility check, plus the rule-specific parameters from
 * the journey YAML configuration.
 */
@Data
@Builder
public class RuleContext {

    // -------------------------------------------------------------------------
    // Customer data (fetched once per eligibility request)
    // -------------------------------------------------------------------------

    /** Customer identifier from the path variable. */
    private final String customerId;

    /** Customer's resolved status, e.g. ACTIVE, SUSPENDED, CLOSED. */
    private final String customerStatus;

    /** ISO 3166-1 alpha-2 country code of the customer's primary address. */
    private final String residencyCountry;

    /** Whether the customer exists in the core system. */
    private final boolean customerExists;

    /** Whether an active fraud marker exists for this customer. */
    private final boolean hasFraudMarker;

    /** Type of the fraud marker, if present. E.g. FRAUD, SUSPECTED_FRAUD. */
    private final String fraudMarkerType;

    /** Whether the customer appears on a sanctions list. */
    private final boolean onSanctionsList;

    /** Whether the customer's address has been verified. */
    private final boolean addressVerified;

    /** Customer's internal credit score. -1 if unavailable. */
    private final int creditScore;

    /** Customer's debt-to-income ratio. -1 if unavailable. */
    private final double debtToIncomeRatio;

    /** Whether the customer has been declared bankrupt within the lookback window. */
    private final boolean hasRecentBankruptcy;

    /** Number of months since the most recent bankruptcy. -1 if never bankrupt. */
    private final int monthsSinceLastBankruptcy;

    /** Customer's age in years. */
    private final int customerAge;

    /** Number of products of the relevant type the customer currently holds. */
    private final int existingProductCount;

    // -------------------------------------------------------------------------
    // Rule parameters (from journey YAML)
    // -------------------------------------------------------------------------

    /**
     * The parameters block from the journey YAML for the specific rule being evaluated.
     * Evaluators cast / extract values from this map using typed helpers.
     */
    private final Map<String, Object> ruleParameters;

    // -------------------------------------------------------------------------
    // Convenience parameter accessors
    // -------------------------------------------------------------------------

    public String getStringParam(String key, String defaultValue) {
        Object val = ruleParameters != null ? ruleParameters.get(key) : null;
        return val != null ? val.toString() : defaultValue;
    }

    public int getIntParam(String key, int defaultValue) {
        Object val = ruleParameters != null ? ruleParameters.get(key) : null;
        if (val instanceof Number n) return n.intValue();
        if (val instanceof String s) return Integer.parseInt(s);
        return defaultValue;
    }

    public double getDoubleParam(String key, double defaultValue) {
        Object val = ruleParameters != null ? ruleParameters.get(key) : null;
        if (val instanceof Number n) return n.doubleValue();
        if (val instanceof String s) return Double.parseDouble(s);
        return defaultValue;
    }

    @SuppressWarnings("unchecked")
    public java.util.List<String> getListParam(String key) {
        Object val = ruleParameters != null ? ruleParameters.get(key) : null;
        if (val instanceof java.util.List<?> list) {
            return (java.util.List<String>) list;
        }
        return java.util.Collections.emptyList();
    }
}
