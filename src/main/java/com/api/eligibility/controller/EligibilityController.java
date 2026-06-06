package com.api.eligibility.controller;

import com.api.eligibility.model.response.EligibilityResponse;
import com.api.eligibility.service.EligibilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST controller exposing the eligibility pre-check endpoint.
 *
 * <p>A single GET endpoint is provided, parameterised by journey name and customer ID.
 * The journey name is used to resolve the appropriate rule configuration; the customer
 * ID is used to fetch the customer data snapshot.
 *
 * <h2>Endpoint</h2>
 * {@code GET /v1/eligibility/{journeyName}/{customerId}}
 *
 * <h2>Usage examples</h2>
 * <pre>
 *   GET /v1/eligibility/personal_loan/CUST-123456
 *   GET /v1/eligibility/CREDIT_CARD/CUST-789012
 * </pre>
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/v1/eligibility")
@RequiredArgsConstructor
@Tag(name = "Eligibility", description = "Customer eligibility pre-check API")
public class EligibilityController {

    private final EligibilityService eligibilityService;

    /**
     * Performs an eligibility pre-check for the given customer and journey.
     *
     * @param journeyName the product journey identifier (case-insensitive), e.g. personal_loan
     * @param customerId  the unique customer identifier
     * @return eligibility outcome with per-rule breakdown
     */
    @GetMapping(
            value    = "/{journeyName}/{customerId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(
            summary     = "Check customer eligibility",
            description = """
                    Evaluates a set of journey-specific eligibility rules for the given customer.
                    
                    Rules are grouped into phases (IDENTITY, FRAUD, RESIDENCY, FINANCIAL, 
                    PRODUCT_ELIGIBILITY) as defined in the journey YAML configuration. The 
                    response includes the overall ELIGIBLE / INELIGIBLE verdict and, when 
                    configured, a per-phase, per-rule breakdown.
                    
                    The `journeyName` path variable is case-insensitive.
                    """
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description  = "Eligibility check completed (ELIGIBLE or INELIGIBLE)",
                    content      = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema    = @Schema(implementation = EligibilityResponse.class),
                            examples  = {
                                    @ExampleObject(name = "Eligible customer",
                                            value = """
                                                    {
                                                      "journey": "PERSONAL_LOAN",
                                                      "customerId": "CUST-123456",
                                                      "status": "ELIGIBLE",
                                                      "summary": "Customer passed all eligibility checks",
                                                      "correlationId": "a1b2c3d4-...",
                                                      "checkedAt": "2025-01-01T10:00:00Z"
                                                    }
                                                    """),
                                    @ExampleObject(name = "Ineligible customer",
                                            value = """
                                                    {
                                                      "journey": "PERSONAL_LOAN",
                                                      "customerId": "CUST-FRAUD-001",
                                                      "status": "INELIGIBLE",
                                                      "summary": "Customer is ineligible. Failed rules: Fraud Marker Check",
                                                      "correlationId": "e5f6g7h8-...",
                                                      "checkedAt": "2025-01-01T10:00:05Z"
                                                    }
                                                    """)
                            }
                    )
            ),
            @ApiResponse(responseCode = "400", description = "Invalid path variable (blank journeyName or customerId)"),
            @ApiResponse(responseCode = "404", description = "Journey not found"),
            @ApiResponse(responseCode = "500", description = "Internal server error")
    })
    public ResponseEntity<EligibilityResponse> checkEligibility(
            @Parameter(description = "Journey / product identifier (case-insensitive)", example = "personal_loan", required = true)
            @PathVariable @NotBlank String journeyName,

            @Parameter(description = "Unique customer identifier", example = "CUST-123456", required = true)
            @PathVariable @NotBlank String customerId) {

        String correlationId = UUID.randomUUID().toString();
        MDC.put("correlationId", correlationId);
        MDC.put("journeyName", journeyName);
        MDC.put("customerId", customerId);

        try {
            EligibilityResponse response = eligibilityService.checkEligibility(
                    journeyName, customerId, correlationId);
            return ResponseEntity.ok(response);
        } finally {
            MDC.clear();
        }
    }
}
