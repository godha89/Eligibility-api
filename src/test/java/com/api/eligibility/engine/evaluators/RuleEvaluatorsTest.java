package com.api.eligibility.engine.evaluators;

import com.api.eligibility.model.rules.RuleContext;
import com.api.eligibility.model.rules.RuleResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fine-grained unit tests for each {@link RuleEvaluators} inner class.
 * No Spring context required — these are pure unit tests.
 */
class RuleEvaluatorsTest {

    // ── Helpers ──────────────────────────────────────────────────────────────

    private RuleContext.RuleContextBuilder baseContext() {
        return RuleContext.builder()
                .customerId("CUST-TEST")
                .customerExists(true)
                .customerStatus("ACTIVE")
                .residencyCountry("GB")
                .addressVerified(true)
                .hasFraudMarker(false)
                .fraudMarkerType(null)
                .onSanctionsList(false)
                .creditScore(700)
                .debtToIncomeRatio(0.30)
                .hasRecentBankruptcy(false)
                .monthsSinceLastBankruptcy(-1)
                .customerAge(35)
                .existingProductCount(0);
    }

    // =========================================================================
    // CUSTOMER_EXISTS
    // =========================================================================
    @Nested @DisplayName("CUSTOMER_EXISTS")
    class CustomerExists {
        private final RuleEvaluators.CustomerExistsEvaluator ev = new RuleEvaluators.CustomerExistsEvaluator();

        @Test void passes_whenExists() {
            var ctx = baseContext().ruleParameters(Map.of()).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenNotExists() {
            var ctx = baseContext().customerExists(false).ruleParameters(Map.of()).build();
            var result = ev.evaluate(ctx);
            assertThat(result.getStatus()).isEqualTo(RuleResult.Status.FAILED);
            assertThat(result.getReason()).contains("CUST-TEST");
        }
    }

    // =========================================================================
    // CUSTOMER_ACTIVE
    // =========================================================================
    @Nested @DisplayName("CUSTOMER_ACTIVE")
    class CustomerActive {
        private final RuleEvaluators.CustomerActiveEvaluator ev = new RuleEvaluators.CustomerActiveEvaluator();

        @Test void passes_whenStatusInAllowed() {
            var ctx = baseContext().customerStatus("ACTIVE")
                    .ruleParameters(Map.of("allowedStatuses", List.of("ACTIVE"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenStatusNotInAllowed() {
            var ctx = baseContext().customerStatus("SUSPENDED")
                    .ruleParameters(Map.of("allowedStatuses", List.of("ACTIVE"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void skipped_whenNoAllowedStatusesConfigured() {
            var ctx = baseContext().ruleParameters(Map.of()).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.SKIPPED);
        }
    }

    // =========================================================================
    // FRAUD_CHECK
    // =========================================================================
    @Nested @DisplayName("FRAUD_CHECK")
    class FraudCheck {
        private final RuleEvaluators.FraudCheckEvaluator ev = new RuleEvaluators.FraudCheckEvaluator();

        @Test void passes_whenNoMarker() {
            var ctx = baseContext().hasFraudMarker(false)
                    .ruleParameters(Map.of("markerTypes", List.of("FRAUD"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenMarkerTypeMatches() {
            var ctx = baseContext().hasFraudMarker(true).fraudMarkerType("FRAUD")
                    .ruleParameters(Map.of("markerTypes", List.of("FRAUD"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void warning_whenMarkerTypeNotInWatchList() {
            // Has marker but it's not a type this journey watches
            var ctx = baseContext().hasFraudMarker(true).fraudMarkerType("INTERNAL_FLAG")
                    .ruleParameters(Map.of("markerTypes", List.of("FRAUD", "SUSPECTED_FRAUD"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.WARNING);
        }
    }

    // =========================================================================
    // SANCTIONS_CHECK
    // =========================================================================
    @Nested @DisplayName("SANCTIONS_CHECK")
    class SanctionsCheck {
        private final RuleEvaluators.SanctionsCheckEvaluator ev = new RuleEvaluators.SanctionsCheckEvaluator();

        @Test void passes_whenNotOnList() {
            var ctx = baseContext().onSanctionsList(false).ruleParameters(Map.of()).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenOnList() {
            var ctx = baseContext().onSanctionsList(true).ruleParameters(Map.of()).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }
    }

    // =========================================================================
    // RESIDENCY_CHECK
    // =========================================================================
    @Nested @DisplayName("RESIDENCY_CHECK")
    class ResidencyCheck {
        private final RuleEvaluators.ResidencyCheckEvaluator ev = new RuleEvaluators.ResidencyCheckEvaluator();

        @Test void passes_whenCountryAllowed() {
            var ctx = baseContext().residencyCountry("GB")
                    .ruleParameters(Map.of("allowedCountries", List.of("GB", "IE"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenCountryNotAllowed() {
            var ctx = baseContext().residencyCountry("US")
                    .ruleParameters(Map.of("allowedCountries", List.of("GB"))).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void skipped_whenNoCountriesConfigured() {
            var ctx = baseContext().ruleParameters(Map.of()).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.SKIPPED);
        }
    }

    // =========================================================================
    // CREDIT_SCORE_CHECK
    // =========================================================================
    @Nested @DisplayName("CREDIT_SCORE_CHECK")
    class CreditScoreCheck {
        private final RuleEvaluators.CreditScoreCheckEvaluator ev = new RuleEvaluators.CreditScoreCheckEvaluator();

        @Test void passes_whenScoreAboveMinimum() {
            var ctx = baseContext().creditScore(720)
                    .ruleParameters(Map.of("minimumScore", 600)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void passes_whenScoreEqualsMinimum() {
            var ctx = baseContext().creditScore(600)
                    .ruleParameters(Map.of("minimumScore", 600)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenScoreBelowMinimum() {
            var ctx = baseContext().creditScore(450)
                    .ruleParameters(Map.of("minimumScore", 600)).build();
            var result = ev.evaluate(ctx);
            assertThat(result.getStatus()).isEqualTo(RuleResult.Status.FAILED);
            assertThat(result.getReason()).contains("450").contains("600");
        }

        @Test void skipped_whenScoreUnavailable() {
            var ctx = baseContext().creditScore(-1)
                    .ruleParameters(Map.of("minimumScore", 600)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.SKIPPED);
        }
    }

    // =========================================================================
    // AGE_CHECK
    // =========================================================================
    @Nested @DisplayName("AGE_CHECK")
    class AgeCheck {
        private final RuleEvaluators.AgeCheckEvaluator ev = new RuleEvaluators.AgeCheckEvaluator();

        @Test void passes_whenWithinRange() {
            var ctx = baseContext().customerAge(35)
                    .ruleParameters(Map.of("minimumAge", 18, "maximumAge", 75)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenBelowMinimumAge() {
            var ctx = baseContext().customerAge(16)
                    .ruleParameters(Map.of("minimumAge", 18, "maximumAge", 75)).build();
            var result = ev.evaluate(ctx);
            assertThat(result.getStatus()).isEqualTo(RuleResult.Status.FAILED);
            assertThat(result.getReason()).contains("16").contains("18");
        }

        @Test void fails_whenAboveMaximumAge() {
            var ctx = baseContext().customerAge(80)
                    .ruleParameters(Map.of("minimumAge", 18, "maximumAge", 75)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void passes_atExactBoundaries() {
            var ctxMin = baseContext().customerAge(18)
                    .ruleParameters(Map.of("minimumAge", 18, "maximumAge", 75)).build();
            var ctxMax = baseContext().customerAge(75)
                    .ruleParameters(Map.of("minimumAge", 18, "maximumAge", 75)).build();
            assertThat(ev.evaluate(ctxMin).getStatus()).isEqualTo(RuleResult.Status.PASSED);
            assertThat(ev.evaluate(ctxMax).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }
    }

    // =========================================================================
    // BANKRUPTCY_CHECK
    // =========================================================================
    @Nested @DisplayName("BANKRUPTCY_CHECK")
    class BankruptcyCheck {
        private final RuleEvaluators.BankruptcyCheckEvaluator ev = new RuleEvaluators.BankruptcyCheckEvaluator();

        @Test void passes_whenNoBankruptcy() {
            var ctx = baseContext().hasRecentBankruptcy(false)
                    .ruleParameters(Map.of("lookbackMonths", 72)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenBankruptcyWithinLookback() {
            var ctx = baseContext().hasRecentBankruptcy(true).monthsSinceLastBankruptcy(36)
                    .ruleParameters(Map.of("lookbackMonths", 72)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void passes_whenBankruptcyOutsideLookback() {
            var ctx = baseContext().hasRecentBankruptcy(true).monthsSinceLastBankruptcy(84)
                    .ruleParameters(Map.of("lookbackMonths", 72)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }
    }

    // =========================================================================
    // EXISTING_PRODUCT_CHECK
    // =========================================================================
    @Nested @DisplayName("EXISTING_PRODUCT_CHECK")
    class ExistingProductCheck {
        private final RuleEvaluators.ExistingProductCheckEvaluator ev = new RuleEvaluators.ExistingProductCheckEvaluator();

        @Test void passes_whenBelowMax() {
            var ctx = baseContext().existingProductCount(1)
                    .ruleParameters(Map.of("productType", "PERSONAL_LOAN", "maxAllowed", 2)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.PASSED);
        }

        @Test void fails_whenAtOrAboveMax() {
            var ctx = baseContext().existingProductCount(2)
                    .ruleParameters(Map.of("productType", "PERSONAL_LOAN", "maxAllowed", 2)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }

        @Test void fails_whenExceedsMax() {
            var ctx = baseContext().existingProductCount(5)
                    .ruleParameters(Map.of("productType", "PERSONAL_LOAN", "maxAllowed", 2)).build();
            assertThat(ev.evaluate(ctx).getStatus()).isEqualTo(RuleResult.Status.FAILED);
        }
    }
}
