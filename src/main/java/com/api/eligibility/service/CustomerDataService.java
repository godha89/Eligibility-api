package com.api.eligibility.service;

import com.api.eligibility.model.CustomerData;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Assembles a {@link CustomerData} snapshot for the eligibility engine.
 *
 * <p><strong>Current implementation:</strong> this is a stub that returns synthetic
 * deterministic data based on the customerId string.  In a production deployment
 * replace the body of {@link #fetchCustomerData(String, String)} with real HTTP
 * client calls to:
 * <ul>
 *   <li>Customer Profile Service — status, age, address, residency</li>
 *   <li>Fraud & Compliance Service — fraud markers, sanctions</li>
 *   <li>Credit Bureau Gateway — credit score, bankruptcy, DTI ratio</li>
 *   <li>Product Holdings Service — existing product count</li>
 * </ul>
 *
 * <p>The method is annotated with Resilience4j {@code @CircuitBreaker} and
 * {@code @Retry} so that transient downstream failures are handled gracefully.
 * The fallback method returns a minimal {@link CustomerData} that will cause the
 * engine to SKIP data-dependent rules rather than crash.
 *
 * <h2>Replacing the stub</h2>
 * <pre>{@code
 * // 1. Inject your HTTP clients (e.g. WebClient or RestClient beans)
 * // 2. Call each service in parallel if latency allows (use CompletableFuture)
 * // 3. Map the responses onto CustomerData fields
 * // 4. Return the assembled CustomerData
 * }</pre>
 */
@Slf4j
@Service
public class CustomerDataService {

    /**
     * Fetches and assembles all customer data required for eligibility evaluation.
     *
     * @param customerId  the customer identifier from the API path variable
     * @param journeyName the journey being evaluated (may be used to decide
     *                    which downstream product-count query to make)
     * @return assembled customer snapshot
     */
    @CircuitBreaker(name = "customerService", fallbackMethod = "fetchCustomerDataFallback")
    @Retry(name = "customerService")
    public CustomerData fetchCustomerData(String customerId, String journeyName) {
        log.debug("Fetching customer data for customerId={} journey={}", customerId, journeyName);

        // -----------------------------------------------------------------------
        // STUB IMPLEMENTATION — replace with real service calls
        // -----------------------------------------------------------------------
        // Deterministic behaviour driven by customerId suffix for easy testing:
        //   CUST-FRAUD-*     → has fraud marker
        //   CUST-SANCTION-*  → on sanctions list
        //   CUST-INELIGIBLE-*→ poor credit, wrong country
        //   anything else    → standard eligible customer
        // -----------------------------------------------------------------------

        boolean hasFraud     = customerId.toUpperCase().contains("FRAUD");
        boolean hasSanction  = customerId.toUpperCase().contains("SANCTION");
        boolean ineligible   = customerId.toUpperCase().contains("INELIGIBLE");
        boolean notFound     = customerId.toUpperCase().contains("NOTFOUND");

        if (notFound) {
            return CustomerData.builder()
                    .customerId(customerId)
                    .exists(false)
                    .build();
        }

        return CustomerData.builder()
                .customerId(customerId)
                .exists(true)
                .status("ACTIVE")
                .countryCode(ineligible ? "US" : "GB")
                .addressVerified(true)
                .hasFraudMarker(hasFraud)
                .fraudMarkerType(hasFraud ? "FRAUD" : null)
                .onSanctionsList(hasSanction)
                .creditScore(ineligible ? 450 : 720)
                .debtToIncomeRatio(ineligible ? 0.60 : 0.30)
                .hasRecentBankruptcy(false)
                .monthsSinceLastBankruptcy(-1)
                .age(35)
                .existingProductCount(0)
                .build();
    }

    /**
     * Resilience4j fallback: invoked when the circuit is open or all retries are exhausted.
     * Returns a safe minimal object so the engine can still run identity-phase rules.
     */
    @SuppressWarnings("unused")
    private CustomerData fetchCustomerDataFallback(
            String customerId, String journeyName, Throwable cause) {

        log.error("CustomerDataService circuit breaker / retry exhausted for customerId={}: {}",
                customerId, cause.getMessage());

        return CustomerData.builder()
                .customerId(customerId)
                .exists(false)          // triggers CUSTOMER_EXISTS rule failure
                .status("UNKNOWN")
                .countryCode("UNKNOWN")
                .addressVerified(false)
                .hasFraudMarker(false)
                .onSanctionsList(false)
                .creditScore(-1)        // triggers SKIPPED on credit score rule
                .debtToIncomeRatio(-1)
                .hasRecentBankruptcy(false)
                .monthsSinceLastBankruptcy(-1)
                .age(-1)
                .existingProductCount(-1)
                .build();
    }
}
