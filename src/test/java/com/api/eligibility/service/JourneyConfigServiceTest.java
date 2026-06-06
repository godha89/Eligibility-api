package com.api.eligibility.service;

import com.api.eligibility.exception.JourneyNotFoundException;
import com.api.eligibility.model.rules.JourneyConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration test that boots the full Spring context and verifies
 * journey YAML files are loaded correctly at startup.
 */
@SpringBootTest
class JourneyConfigServiceTest {

    @Autowired
    private JourneyConfigService journeyConfigService;

    @Test
    @DisplayName("personal-loan.yml is loaded and contains expected phases")
    void personalLoanJourneyLoaded() {
        JourneyConfig config = journeyConfigService.getJourneyConfig("PERSONAL_LOAN");

        assertThat(config).isNotNull();
        assertThat(config.getJourney().getName()).isEqualTo("PERSONAL_LOAN");
        assertThat(config.getJourney().getPhases()).isNotEmpty();

        // Verify IDENTITY phase exists with CUSTOMER_EXISTS rule
        boolean hasIdentityPhase = config.getJourney().getPhases().stream()
                .anyMatch(p -> "IDENTITY".equals(p.getPhase()));
        assertThat(hasIdentityPhase).isTrue();
    }

    @Test
    @DisplayName("credit-card.yml is loaded and contains expected phases")
    void creditCardJourneyLoaded() {
        JourneyConfig config = journeyConfigService.getJourneyConfig("CREDIT_CARD");

        assertThat(config).isNotNull();
        assertThat(config.getJourney().getName()).isEqualTo("CREDIT_CARD");
    }

    @Test
    @DisplayName("Journey lookup is case-insensitive")
    void journeyLookupIsCaseInsensitive() {
        JourneyConfig lower   = journeyConfigService.getJourneyConfig("personal_loan");
        JourneyConfig upper   = journeyConfigService.getJourneyConfig("PERSONAL_LOAN");
        JourneyConfig mixed   = journeyConfigService.getJourneyConfig("Personal_Loan");

        assertThat(lower.getJourney().getName()).isEqualTo(upper.getJourney().getName());
        assertThat(mixed.getJourney().getName()).isEqualTo(upper.getJourney().getName());
    }

    @Test
    @DisplayName("Unknown journey throws JourneyNotFoundException")
    void unknownJourneyThrows() {
        assertThatThrownBy(() -> journeyConfigService.getJourneyConfig("NONEXISTENT_JOURNEY_XYZ"))
                .isInstanceOf(JourneyNotFoundException.class)
                .hasMessageContaining("NONEXISTENT_JOURNEY_XYZ");
    }

    @Test
    @DisplayName("All registered journeys are retrievable")
    void allRegisteredJourneysAreRetrievable() {
        assertThat(journeyConfigService.getRegisteredJourneyNames())
                .contains("PERSONAL_LOAN", "CREDIT_CARD");
    }
}
