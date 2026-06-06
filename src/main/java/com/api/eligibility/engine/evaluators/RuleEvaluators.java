package com.api.eligibility.engine.evaluators;

import com.api.eligibility.engine.RuleEvaluator;
import com.api.eligibility.model.rules.RuleContext;
import com.api.eligibility.model.rules.RuleResult;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Concrete rule evaluators.
 *
 * <p>Each inner class handles exactly one {@code ruleId}. They are auto-discovered
 * by Spring as {@code @Component} beans and registered by the
 * {@link com.api.eligibility.engine.EligibilityRuleEngine} at startup.
 *
 * <p>To add a new rule:
 * <ol>
 *   <li>Add a new {@code @Component} class here (or in its own file).</li>
 *   <li>Implement {@code getRuleId()} and {@code evaluate()}.</li>
 *   <li>Reference the ruleId in the relevant journey YAML file(s).</li>
 * </ol>
 */
public final class RuleEvaluators {

    private RuleEvaluators() {}

    // =========================================================================
    // IDENTITY phase
    // =========================================================================

    /** Verifies the customer record exists in the core system. */
    @Component
    public static class CustomerExistsEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "CUSTOMER_EXISTS"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            if (!ctx.isCustomerExists()) {
                return RuleResult.failed(getRuleId(), "Customer Existence Check",
                        "No customer record found for ID: " + ctx.getCustomerId());
            }
            return RuleResult.passed(getRuleId(), "Customer Existence Check");
        }
    }

    /** Verifies the customer account is in an allowed status. */
    @Component
    public static class CustomerActiveEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "CUSTOMER_ACTIVE"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            List<String> allowed = ctx.getListParam("allowedStatuses");
            if (allowed.isEmpty()) {
                return RuleResult.skipped(getRuleId(), "Customer Active Status",
                        "No allowedStatuses configured for this journey");
            }
            if (!allowed.contains(ctx.getCustomerStatus())) {
                return RuleResult.failed(getRuleId(), "Customer Active Status",
                        "Customer status '%s' is not in allowed set %s"
                                .formatted(ctx.getCustomerStatus(), allowed));
            }
            return RuleResult.passed(getRuleId(), "Customer Active Status");
        }
    }

    // =========================================================================
    // FRAUD phase
    // =========================================================================

    /** Checks whether the customer has an active fraud marker of a configured type. */
    @Component
    public static class FraudCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "FRAUD_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            if (!ctx.isHasFraudMarker()) {
                return RuleResult.passed(getRuleId(), "Fraud Marker Check");
            }
            List<String> watchedTypes = ctx.getListParam("markerTypes");
            if (!watchedTypes.isEmpty() && !watchedTypes.contains(ctx.getFraudMarkerType())) {
                // The customer has a marker but it's not a type this journey cares about
                return RuleResult.warning(getRuleId(), "Fraud Marker Check",
                        "Fraud marker of type '%s' present but not in watch-list for this journey"
                                .formatted(ctx.getFraudMarkerType()));
            }
            return RuleResult.failed(getRuleId(), "Fraud Marker Check",
                    "Active fraud marker of type '%s' prevents eligibility"
                            .formatted(ctx.getFraudMarkerType()));
        }
    }

    /** Checks whether the customer appears on a sanctions list. */
    @Component
    public static class SanctionsCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "SANCTIONS_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            if (ctx.isOnSanctionsList()) {
                return RuleResult.failed(getRuleId(), "Sanctions Screening",
                        "Customer appears on a sanctions screening list");
            }
            return RuleResult.passed(getRuleId(), "Sanctions Screening");
        }
    }

    // =========================================================================
    // RESIDENCY phase
    // =========================================================================

    /** Checks the customer's country of residence against the journey's allowlist. */
    @Component
    public static class ResidencyCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "RESIDENCY_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            List<String> allowedCountries = ctx.getListParam("allowedCountries");
            if (allowedCountries.isEmpty()) {
                return RuleResult.skipped(getRuleId(), "Residency Check",
                        "No allowedCountries configured — skipping residency check");
            }
            if (!allowedCountries.contains(ctx.getResidencyCountry())) {
                return RuleResult.failed(getRuleId(), "Residency Check",
                        "Customer residency country '%s' is not in allowed set %s"
                                .formatted(ctx.getResidencyCountry(), allowedCountries));
            }
            return RuleResult.passed(getRuleId(), "Residency Check");
        }
    }

    /** Checks whether the customer's address has been formally verified. */
    @Component
    public static class AddressVerifiedEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "ADDRESS_VERIFIED"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            if (!ctx.isAddressVerified()) {
                return RuleResult.warning(getRuleId(), "Address Verification",
                        "Customer address has not been verified — manual review may be required");
            }
            return RuleResult.passed(getRuleId(), "Address Verification");
        }
    }

    // =========================================================================
    // FINANCIAL phase
    // =========================================================================

    /** Checks the customer's credit score against a minimum threshold. */
    @Component
    public static class CreditScoreCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "CREDIT_SCORE_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            int minimum = ctx.getIntParam("minimumScore", 600);
            int score = ctx.getCreditScore();
            if (score < 0) {
                return RuleResult.skipped(getRuleId(), "Credit Score Check",
                        "Credit score unavailable — check could not be completed");
            }
            if (score < minimum) {
                return RuleResult.failed(getRuleId(), "Credit Score Check",
                        "Credit score %d is below minimum required score of %d"
                                .formatted(score, minimum));
            }
            return RuleResult.passed(getRuleId(), "Credit Score Check");
        }
    }

    /** Checks the customer's debt-to-income ratio against a maximum threshold. */
    @Component
    public static class ExistingDebtCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "EXISTING_DEBT_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            double max = ctx.getDoubleParam("maxDebtToIncomeRatio", 0.45);
            double ratio = ctx.getDebtToIncomeRatio();
            if (ratio < 0) {
                return RuleResult.skipped(getRuleId(), "Existing Debt Check",
                        "Debt-to-income ratio unavailable");
            }
            if (ratio > max) {
                return RuleResult.failed(getRuleId(), "Existing Debt Check",
                        "Debt-to-income ratio %.2f exceeds maximum allowed %.2f"
                                .formatted(ratio, max));
            }
            return RuleResult.passed(getRuleId(), "Existing Debt Check");
        }
    }

    /** Checks for recent bankruptcy within a configurable lookback window. */
    @Component
    public static class BankruptcyCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "BANKRUPTCY_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            int lookbackMonths = ctx.getIntParam("lookbackMonths", 72);
            if (ctx.isHasRecentBankruptcy()) {
                int months = ctx.getMonthsSinceLastBankruptcy();
                if (months < lookbackMonths) {
                    return RuleResult.failed(getRuleId(), "Bankruptcy Check",
                            "Bankruptcy declared %d months ago; minimum lookback is %d months"
                                    .formatted(months, lookbackMonths));
                }
            }
            return RuleResult.passed(getRuleId(), "Bankruptcy Check");
        }
    }

    // =========================================================================
    // PRODUCT_ELIGIBILITY phase
    // =========================================================================

    /** Verifies the customer is within the minimum and maximum age bounds for the product. */
    @Component
    public static class AgeCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "AGE_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            int minAge = ctx.getIntParam("minimumAge", 18);
            int maxAge = ctx.getIntParam("maximumAge", Integer.MAX_VALUE);
            int age = ctx.getCustomerAge();
            if (age < minAge) {
                return RuleResult.failed(getRuleId(), "Age Check",
                        "Customer age %d is below minimum age of %d".formatted(age, minAge));
            }
            if (age > maxAge) {
                return RuleResult.failed(getRuleId(), "Age Check",
                        "Customer age %d exceeds maximum age of %d".formatted(age, maxAge));
            }
            return RuleResult.passed(getRuleId(), "Age Check");
        }
    }

    /** Checks the customer doesn't already hold the maximum number of this product type. */
    @Component
    public static class ExistingProductCheckEvaluator implements RuleEvaluator {

        @Override
        public String getRuleId() { return "EXISTING_PRODUCT_CHECK"; }

        @Override
        public RuleResult evaluate(RuleContext ctx) {
            int maxAllowed = ctx.getIntParam("maxAllowed", 1);
            int existing = ctx.getExistingProductCount();
            if (existing >= maxAllowed) {
                String productType = ctx.getStringParam("productType", "this product");
                return RuleResult.failed(getRuleId(), "Existing Product Check",
                        "Customer already holds %d '%s' product(s); maximum allowed is %d"
                                .formatted(existing, productType, maxAllowed));
            }
            return RuleResult.passed(getRuleId(), "Existing Product Check");
        }
    }
}
