package com.api.eligibility;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;

/**
 * Eligibility Pre-Checks API
 *
 * <p>A journey-driven eligibility engine that evaluates a set of configurable rules
 * (fraud, residency, credit, product-specific, etc.) for a given customer and product
 * journey, without requiring code changes to add new journeys or adjust rule parameters.
 *
 * <p>Key design decisions:
 * <ul>
 *   <li>Journey configurations live in {@code src/main/resources/journeys/*.yml}</li>
 *   <li>Business rules are authored in Drools DRL ({@code src/main/resources/rules/*.drl})</li>
 *   <li>Rules and journeys are fully decoupled: journeys declare <em>which</em> rules run
 *       and with what parameters; Drools DRL defines <em>how</em> each rule evaluates</li>
 *   <li>New journeys = new YAML file only; new rule logic = new DRL + Java RuleEvaluator only</li>
 * </ul>
 *
 * @see <a href="/swagger-ui.html">Swagger UI</a>
 */
@SpringBootApplication
@EnableCaching
@EnableConfigurationProperties
public class EligibilityApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(EligibilityApiApplication.class, args);
    }
}
