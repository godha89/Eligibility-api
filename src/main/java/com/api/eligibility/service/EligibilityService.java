package com.api.eligibility.service;

import com.api.eligibility.engine.EligibilityRuleEngine;
import com.api.eligibility.model.CustomerData;
import com.api.eligibility.model.rules.JourneyConfig;
import com.api.eligibility.model.response.EligibilityResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Application-layer service that orchestrates an eligibility check.
 *
 * <p>This service sits between the REST controller and the domain-layer engine.
 * Its responsibilities are:
 * <ol>
 *   <li>Resolve the journey configuration via {@link JourneyConfigService}.</li>
 *   <li>Fetch the customer data snapshot via {@link CustomerDataService}.</li>
 *   <li>Delegate evaluation to {@link EligibilityRuleEngine}.</li>
 *   <li>Return the result to the controller.</li>
 * </ol>
 *
 * <p>Cross-cutting concerns (logging, metrics, MDC) are applied in the controller
 * and via AOP aspects rather than here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EligibilityService {

    private final JourneyConfigService journeyConfigService;
    private final CustomerDataService  customerDataService;
    private final EligibilityRuleEngine ruleEngine;

    /**
     * Performs an eligibility check for the given customer and journey.
     *
     * @param journeyName   case-insensitive journey identifier
     * @param customerId    customer identifier
     * @param correlationId request-scoped correlation id
     * @return the eligibility response
     */
    public EligibilityResponse checkEligibility(
            String journeyName,
            String customerId,
            String correlationId) {

        log.info("[{}] Eligibility check requested: journey={} customerId={}",
                correlationId, journeyName, customerId);

        // 1. Resolve journey config (throws JourneyNotFoundException if absent)
        JourneyConfig journeyConfig = journeyConfigService.getJourneyConfig(journeyName);

        // 2. Fetch customer data
        CustomerData customerData = customerDataService.fetchCustomerData(customerId, journeyName);

        // 3. Evaluate
        return ruleEngine.evaluate(journeyConfig, customerData, correlationId);
    }
}
