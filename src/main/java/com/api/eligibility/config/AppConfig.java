package com.api.eligibility.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Application-level configuration beans.
 */
@Configuration
public class AppConfig {

    // -------------------------------------------------------------------------
    // OpenAPI / Swagger
    // -------------------------------------------------------------------------

    @Bean
    public OpenAPI eligibilityOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Eligibility Pre-Checks API")
                        .description("""
                                A journey-driven eligibility engine that evaluates configurable 
                                rule sets (fraud, residency, credit, product-specific, and more) 
                                for a given customer and product journey.
                                
                                Rules and journeys are fully decoupled: journeys declare *which* 
                                rules run and with what parameters; evaluators define *how* each 
                                rule is assessed. New journeys require only a new YAML file.
                                """)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Platform Engineering")
                                .email("platform-engineering@example.com"))
                        .license(new License()
                                .name("Internal — Proprietary")
                                .url("https://internal.example.com/licenses")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local development"),
                        new Server().url("https://eligibility-api.dev.example.com").description("Dev"),
                        new Server().url("https://eligibility-api.staging.example.com").description("Staging")
                ));
    }

    // -------------------------------------------------------------------------
    // Cache — Caffeine
    // -------------------------------------------------------------------------

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager("journeyConfigs");
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(60, TimeUnit.MINUTES)
                .maximumSize(100));
        return manager;
    }
}
