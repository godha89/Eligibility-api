package com.api.eligibility.model;

import lombok.Builder;
import lombok.Data;

/**
 * Snapshot of customer data assembled from upstream service calls.
 *
 * <p>This object is constructed once per eligibility request and passed into the
 * rule engine. Downstream services (customer profile, fraud, credit bureau, etc.)
 * each contribute a subset of fields.
 *
 * <p>In a real implementation these fields would be populated from HTTP clients
 * calling the respective microservices. The stub implementation in
 * {@link com.api.eligibility.service.CustomerDataService} returns synthetic data
 * suitable for development and testing.
 */
@Data
@Builder
public class CustomerData {

    // --- Core identity ---
    private String customerId;
    private boolean exists;
    private String status;           // ACTIVE | SUSPENDED | CLOSED

    // --- Residency ---
    private String countryCode;      // ISO 3166-1 alpha-2, e.g. GB
    private boolean addressVerified;

    // --- Fraud / compliance ---
    private boolean hasFraudMarker;
    private String fraudMarkerType;
    private boolean onSanctionsList;

    // --- Financial ---
    private int creditScore;
    private double debtToIncomeRatio;
    private boolean hasRecentBankruptcy;
    private int monthsSinceLastBankruptcy;

    // --- Demographics ---
    private int age;

    // --- Product holding ---
    private int existingProductCount; // count matching productType from journey config
}
