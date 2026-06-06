package com.api.eligibility;

import com.api.eligibility.model.response.EligibilityResponse;
import com.api.eligibility.model.rules.RuleResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration tests that boot a real server on a random port
 * and exercise the full HTTP stack including journey YAML loading.
 *
 * <p>These tests use the stub {@code CustomerDataService} which derives
 * deterministic data from the customerId string.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EligibilityApiIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    private String url(String journey, String customerId) {
        return "http://localhost:" + port + "/v1/eligibility/" + journey + "/" + customerId;
    }

    // -------------------------------------------------------------------------
    // Personal Loan journey
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Personal Loan journey — end-to-end")
    class PersonalLoanE2E {

        @Test
        @DisplayName("Standard eligible customer → ELIGIBLE")
        void eligibleCustomer() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-123456"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody()).isNotNull();
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.ELIGIBLE);
            assertThat(resp.getBody().getCorrelationId()).isNotNull();
            assertThat(resp.getBody().getCheckedAt()).isNotNull();
        }

        @Test
        @DisplayName("Customer with FRAUD in ID → INELIGIBLE")
        void fraudCustomer() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-FRAUD-001"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
            assertThat(resp.getBody().getPhases()).isNotNull();

            // FRAUD_CHECK must appear as FAILED
            boolean fraudRuleFailed = resp.getBody().getPhases().stream()
                    .flatMap(p -> p.getRules().stream())
                    .anyMatch(r -> "FRAUD_CHECK".equals(r.getRuleId())
                            && r.getStatus() == RuleResult.Status.FAILED);
            assertThat(fraudRuleFailed).isTrue();
        }

        @Test
        @DisplayName("Customer with SANCTION in ID → INELIGIBLE")
        void sanctionedCustomer() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-SANCTION-001"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
        }

        @Test
        @DisplayName("Customer with INELIGIBLE in ID (low score, wrong country) → INELIGIBLE")
        void ineligibleCustomer() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-INELIGIBLE-001"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
        }

        @Test
        @DisplayName("Customer with NOTFOUND in ID → INELIGIBLE (identity check fails)")
        void notFoundCustomer() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-NOTFOUND-001"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.INELIGIBLE);
        }
    }

    // -------------------------------------------------------------------------
    // Credit Card journey
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Credit Card journey — end-to-end")
    class CreditCardE2E {

        @Test
        @DisplayName("Standard eligible customer → ELIGIBLE on credit_card journey")
        void eligibleOnCreditCard() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("credit_card", "CUST-456789"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.ELIGIBLE);
            assertThat(resp.getBody().getJourney()).isEqualTo("CREDIT_CARD");
        }
    }

    // -------------------------------------------------------------------------
    // Journey name resolution
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Journey name resolution")
    class JourneyNameResolution {

        @Test
        @DisplayName("Journey name is case-insensitive")
        void caseInsensitiveJourneyName() {
            ResponseEntity<EligibilityResponse> lower =
                    restTemplate.getForEntity(url("personal_loan", "CUST-001"), EligibilityResponse.class);
            ResponseEntity<EligibilityResponse> upper =
                    restTemplate.getForEntity(url("PERSONAL_LOAN", "CUST-001"), EligibilityResponse.class);

            assertThat(lower.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(upper.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(lower.getBody().getStatus()).isEqualTo(upper.getBody().getStatus());
        }

        @Test
        @DisplayName("Unknown journey returns 404 with ERROR status")
        void unknownJourneyReturns404() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("unknown_journey_xyz", "CUST-001"), EligibilityResponse.class);

            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(resp.getBody().getStatus()).isEqualTo(EligibilityResponse.EligibilityStatus.ERROR);
            assertThat(resp.getBody().getError().getCode()).isEqualTo("JOURNEY_NOT_FOUND");
        }
    }

    // -------------------------------------------------------------------------
    // Response structure
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("Response structure validation")
    class ResponseStructure {

        @Test
        @DisplayName("Response includes correlationId, checkedAt, and journey fields")
        void responseHasRequiredFields() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-001"), EligibilityResponse.class);

            EligibilityResponse body = resp.getBody();
            assertThat(body.getCorrelationId()).isNotBlank();
            assertThat(body.getCheckedAt()).isNotNull();
            assertThat(body.getJourney()).isEqualTo("PERSONAL_LOAN");
            assertThat(body.getCustomerId()).isEqualTo("CUST-001");
            assertThat(body.getSummary()).isNotBlank();
        }

        @Test
        @DisplayName("Response includes phases breakdown by default")
        void responseIncludesPhases() {
            ResponseEntity<EligibilityResponse> resp =
                    restTemplate.getForEntity(url("personal_loan", "CUST-001"), EligibilityResponse.class);

            assertThat(resp.getBody().getPhases()).isNotNull().isNotEmpty();
            resp.getBody().getPhases().forEach(phase -> {
                assertThat(phase.getPhase()).isNotBlank();
                assertThat(phase.getStatus()).isNotNull();
                assertThat(phase.getRules()).isNotEmpty();
                phase.getRules().forEach(rule -> {
                    assertThat(rule.getRuleId()).isNotBlank();
                    assertThat(rule.getRuleName()).isNotBlank();
                    assertThat(rule.getStatus()).isNotNull();
                    assertThat(rule.getReason()).isNotBlank();
                });
            });
        }
    }
}
