package com.api.eligibility.controller;

import com.api.eligibility.engine.EligibilityRuleEngine;
import com.api.eligibility.service.JourneyConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;

/**
 * Diagnostic / admin endpoints for inspecting the loaded configuration.
 *
 * <p>These endpoints are useful during development and for support queries.
 * Secure them behind an admin role in production.
 *
 * <h2>Endpoints</h2>
 * <ul>
 *   <li>{@code GET /v1/admin/journeys} — list all registered journey names</li>
 *   <li>{@code GET /v1/admin/rules}    — list all registered ruleId evaluators</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Diagnostic endpoints (secure in production)")
public class AdminController {

    private final JourneyConfigService journeyConfigService;
    private final EligibilityRuleEngine ruleEngine;

    @GetMapping("/journeys")
    @Operation(summary = "List all registered journey names",
               description = "Returns the set of journey identifiers loaded from YAML files at startup.")
    public ResponseEntity<Map<String, Object>> listJourneys() {
        Set<String> journeys = journeyConfigService.getRegisteredJourneyNames();
        return ResponseEntity.ok(Map.of(
                "count", journeys.size(),
                "journeys", journeys
        ));
    }

    @GetMapping("/rules")
    @Operation(summary = "List all registered rule evaluators",
               description = "Returns all ruleId values that have a registered RuleEvaluator bean.")
    public ResponseEntity<Map<String, Object>> listRules() {
        Set<String> ruleIds = ruleEngine.getEvaluatorRegistry().keySet();
        return ResponseEntity.ok(Map.of(
                "count", ruleIds.size(),
                "ruleIds", ruleIds
        ));
    }
}
