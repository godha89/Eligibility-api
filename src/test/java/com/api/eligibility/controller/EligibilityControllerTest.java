package com.api.eligibility.controller;

import com.api.eligibility.model.response.EligibilityResponse;
import com.api.eligibility.service.EligibilityService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Slice test for {@link EligibilityController}.
 */
@WebMvcTest(EligibilityController.class)
class EligibilityControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private EligibilityService eligibilityService;

    @Test
    @DisplayName("GET /v1/eligibility/{journey}/{customerId} returns 200 with ELIGIBLE status")
    void returnsEligibleResponse() throws Exception {
        EligibilityResponse stubResponse = EligibilityResponse.builder()
                .journey("PERSONAL_LOAN")
                .customerId("CUST-123456")
                .status(EligibilityResponse.EligibilityStatus.ELIGIBLE)
                .summary("Customer passed all eligibility checks")
                .correlationId("test-correlation-id")
                .checkedAt(Instant.now())
                .build();

        when(eligibilityService.checkEligibility(anyString(), anyString(), anyString()))
                .thenReturn(stubResponse);

        mockMvc.perform(get("/v1/eligibility/personal_loan/CUST-123456")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("ELIGIBLE"))
                .andExpect(jsonPath("$.journey").value("PERSONAL_LOAN"))
                .andExpect(jsonPath("$.customerId").value("CUST-123456"));
    }

    @Test
    @DisplayName("GET /v1/eligibility/{journey}/{customerId} returns 200 with INELIGIBLE status")
    void returnsIneligibleResponse() throws Exception {
        EligibilityResponse stubResponse = EligibilityResponse.builder()
                .journey("PERSONAL_LOAN")
                .customerId("CUST-FRAUD-001")
                .status(EligibilityResponse.EligibilityStatus.INELIGIBLE)
                .summary("Customer is ineligible. Failed rules: Fraud Marker Check")
                .correlationId("test-correlation-id-2")
                .checkedAt(Instant.now())
                .build();

        when(eligibilityService.checkEligibility(anyString(), anyString(), anyString()))
                .thenReturn(stubResponse);

        mockMvc.perform(get("/v1/eligibility/personal_loan/CUST-FRAUD-001")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INELIGIBLE"));
    }
}
