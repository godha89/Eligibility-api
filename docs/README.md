# Eligibility Pre-Checks API

A **journey-driven eligibility engine** built with Spring Boot 3 and JDK 21.  
The API evaluates a configurable set of business rules (fraud, residency, credit, product-specific, and more) for a given customer and product journey — without requiring code changes to add new journeys or adjust rule thresholds.

---

## Table of Contents

1. [Architecture Overview](#1-architecture-overview)
2. [Quick Start](#2-quick-start)
3. [API Reference](#3-api-reference)
4. [Project Structure](#4-project-structure)
5. [Design Decisions — Why Not Drools?](#5-design-decisions--why-not-drools)
6. [Journey Configuration Schema](#6-journey-configuration-schema)
7. [How to Add a New Journey](#7-how-to-add-a-new-journey)
8. [How to Add a New Rule](#8-how-to-add-a-new-rule)
9. [Sequence Diagram](#9-sequence-diagram)
10. [Process Flow Diagram](#10-process-flow-diagram)
11. [Configuration Reference](#11-configuration-reference)
12. [Testing Guide](#12-testing-guide)
13. [Production Readiness Checklist](#13-production-readiness-checklist)
14. [FAQ](#14-faq)

---

## 1. Architecture Overview

```
┌──────────────────────────────────────────────────────────────────┐
│                        REST Layer                                │
│   GET /v1/eligibility/{journeyName}/{customerId}                 │
│                  EligibilityController                           │
└───────────────────────────┬──────────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────────┐
│                     Application Layer                            │
│                     EligibilityService                           │
│   ┌────────────────────┐    ┌─────────────────────────────────┐  │
│   │ JourneyConfigService│   │    CustomerDataService          │  │
│   │ (YAML → JourneyConfig)  │ (stub → real HTTP clients)      │  │
│   └────────┬───────────┘    └───────────────┬─────────────────┘  │
└────────────┼───────────────────────────────┼────────────────────┘
             │                               │
┌────────────▼───────────────────────────────▼────────────────────┐
│                       Domain Layer                               │
│                   EligibilityRuleEngine                          │
│                                                                  │
│  Phase: IDENTITY  →  Phase: FRAUD  →  Phase: RESIDENCY  →  ...  │
│                                                                  │
│  RuleEvaluator registry (one Spring bean per ruleId)            │
│  ┌─────────────────┐ ┌──────────────┐ ┌───────────────────────┐ │
│  │CustomerExistsEv.│ │FraudCheckEv. │ │CreditScoreCheckEv.    │ │
│  └─────────────────┘ └──────────────┘ └───────────────────────┘ │
└──────────────────────────────────────────────────────────────────┘
             │
┌────────────▼──────────────────────────────────────────────────────┐
│           Journey Config Files (classpath:journeys/*.yml)         │
│   personal-loan.yml    credit-card.yml    my-new-journey.yml      │
└───────────────────────────────────────────────────────────────────┘
```

### Key design principles

| Principle | Implementation |
|-----------|---------------|
| **Open/Closed** | Add journeys (YAML) or rules (Java class) without modifying existing code |
| **Single Responsibility** | Each `RuleEvaluator` handles exactly one ruleId |
| **Config as Code** | Journey YAML files are version-controlled alongside the service |
| **Fail-safe** | Circuit breaker + retry on downstream calls; unknown rules are SKIPPED not crashed |
| **Observable** | Correlation IDs on every request, MDC logging, Prometheus metrics, Actuator |

---

## 2. Quick Start

### Prerequisites

- JDK 21+
- Gradle 8+ (or use the included wrapper)

### Run locally

```bash
# Clone and build
git clone https://github.com/your-org/eligibility-api.git
cd eligibility-api

# Run
./gradlew bootRun

# Check health
curl http://localhost:8080/actuator/health

# Test an eligible customer
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-123456" | jq .

# Test an ineligible customer (fraud marker)
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-FRAUD-001" | jq .
```

### Swagger UI

Open [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

### Run tests

```bash
./gradlew test

# With coverage report
./gradlew jacocoTestReport
open build/reports/jacoco/test/html/index.html
```

---

## 3. API Reference

### Endpoint

```
GET /v1/eligibility/{journeyName}/{customerId}
```

| Parameter | Type | Description |
|-----------|------|-------------|
| `journeyName` | path | Case-insensitive journey identifier, e.g. `personal_loan`, `CREDIT_CARD` |
| `customerId` | path | Unique customer identifier |

### Response

```jsonc
{
  "journey": "PERSONAL_LOAN",
  "customerId": "CUST-123456",
  "status": "ELIGIBLE",             // ELIGIBLE | INELIGIBLE | ERROR
  "summary": "Customer passed all eligibility checks",
  "correlationId": "a1b2c3d4-e5f6-...",
  "checkedAt": "2025-01-01T10:00:00Z",
  "phases": [
    {
      "phase": "IDENTITY",
      "status": "PASSED",
      "rules": [
        {
          "ruleId": "CUSTOMER_EXISTS",
          "ruleName": "Customer Existence Check",
          "status": "PASSED",
          "reason": "Check passed",
          "critical": true
        }
      ]
    },
    {
      "phase": "FRAUD",
      "status": "FAILED",
      "rules": [
        {
          "ruleId": "FRAUD_CHECK",
          "ruleName": "Fraud Marker Check",
          "status": "FAILED",
          "reason": "Active fraud marker of type 'FRAUD' prevents eligibility",
          "critical": true
        }
      ]
    }
  ]
}
```

### HTTP Status Codes

| Code | Meaning |
|------|---------|
| `200 OK` | Check completed (inspect `status` field for ELIGIBLE/INELIGIBLE) |
| `400 Bad Request` | Blank path variable |
| `404 Not Found` | Journey name has no corresponding YAML config |
| `500 Internal Server Error` | Unexpected failure |

---

## 4. Project Structure

```
eligibility-api/
├── build.gradle
├── settings.gradle
├── docs/
│   ├── README.md                          ← this file
│   └── guides/
│       └── JOURNEY_CONFIG_SCHEMA.md
├── src/
│   ├── main/
│   │   ├── java/com/api/eligibility/
│   │   │   ├── EligibilityApiApplication.java
│   │   │   ├── config/
│   │   │   │   └── AppConfig.java         ← OpenAPI + Cache beans
│   │   │   ├── controller/
│   │   │   │   └── EligibilityController.java
│   │   │   ├── service/
│   │   │   │   ├── EligibilityService.java
│   │   │   │   ├── JourneyConfigService.java
│   │   │   │   └── CustomerDataService.java (stub)
│   │   │   ├── engine/
│   │   │   │   ├── RuleEvaluator.java     ← interface
│   │   │   │   ├── EligibilityRuleEngine.java
│   │   │   │   └── evaluators/
│   │   │   │       └── RuleEvaluators.java ← all concrete evaluators
│   │   │   ├── model/
│   │   │   │   ├── CustomerData.java
│   │   │   │   ├── response/
│   │   │   │   │   └── EligibilityResponse.java
│   │   │   │   └── rules/
│   │   │   │       ├── JourneyConfig.java
│   │   │   │       ├── RuleContext.java
│   │   │   │       └── RuleResult.java
│   │   │   └── exception/
│   │   │       ├── JourneyNotFoundException.java
│   │   │       └── GlobalExceptionHandler.java
│   │   └── resources/
│   │       ├── application.yml
│   │       └── journeys/
│   │           ├── personal-loan.yml      ← journey configs
│   │           └── credit-card.yml
│   └── test/
│       └── java/com/api/eligibility/
│           ├── controller/
│           │   └── EligibilityControllerTest.java
│           └── engine/
│               └── EligibilityRuleEngineTest.java
```

---

## 5. Design Decisions — Why Not Drools?

This is a common and valid question for a rule-engine project. Here is a transparent analysis:

### Option A: Drools (KIE / Drools 9)

**Pros:**
- DRL syntax lets non-developers author rules
- Built-in conflict resolution, salience, agenda
- Rich tooling (Business Central / BRMS)
- Excel decision table support

**Cons:**
- Significant runtime overhead (Rete algorithm, KIE session management)
- Steep learning curve for DRL and KIE lifecycle
- Drools 9 had breaking API changes from Drools 7/8; community fragmentation
- Over-engineering for a moderate number of rules with clear Java implementations
- KIE session lifecycle needs careful management in high-throughput APIs

### Option B: This implementation — Strategy Pattern + YAML config (chosen)

**Pros:**
- Zero framework overhead; evaluation is plain Java
- Rules are Spring beans — full DI, mocking, unit testing with JUnit
- YAML config gives a clean separation between *which rules run* and *how they evaluate*
- Extending to 50+ rules is still straightforward
- No new DSL to learn for developers

**Cons:**
- Business analysts cannot author rules without a developer
- No built-in forward/backward chaining (not required here)

### When to reconsider Drools

Introduce Drools if **all** of the following become true:
- Business analysts need to self-serve rule changes without deployment
- You need complex inter-rule reasoning (forward chaining, inference)
- You have 100+ rules with complex conflict resolution needs

The architecture is designed to accommodate a Drools migration: the `RuleEvaluator` interface can be reimplemented as a Drools delegate while the rest of the system remains unchanged.

---

## 6. Journey Configuration Schema

Full schema reference: `docs/guides/JOURNEY_CONFIG_SCHEMA.md`

### Minimal example

```yaml
journey:
  name: MY_JOURNEY            # matches path variable, upper-snake-case
  displayName: "My Journey"
  version: "1.0.0"
  description: "..."

  settings:
    stopOnFirstFailure: false
    allowPartialSuccess: false
    responseIncludeRuleDetails: true

  phases:
    - phase: IDENTITY
      stopPhaseOnFailure: true
      rules:
        - ruleId: CUSTOMER_EXISTS
          name: "Customer Existence Check"
          critical: true
          parameters: {}
```

---

## 7. How to Add a New Journey

> **Time required:** ~15 minutes. Zero Java code changes needed.

### Step 1 — Create the YAML file

```bash
touch src/main/resources/journeys/mortgage.yml
```

### Step 2 — Define the journey

```yaml
journey:
  name: MORTGAGE
  displayName: "Mortgage Application"
  version: "1.0.0"
  description: "Eligibility checks for mortgage applications"

  settings:
    stopOnFirstFailure: false
    allowPartialSuccess: false
    responseIncludeRuleDetails: true

  phases:
    - phase: IDENTITY
      stopPhaseOnFailure: true
      rules:
        - ruleId: CUSTOMER_EXISTS
          name: "Customer Existence Check"
          critical: true
          parameters: {}
        - ruleId: CUSTOMER_ACTIVE
          name: "Customer Active Status"
          critical: true
          parameters:
            allowedStatuses: [ "ACTIVE" ]

    - phase: FRAUD
      stopPhaseOnFailure: false
      rules:
        - ruleId: FRAUD_CHECK
          name: "Fraud Marker Check"
          critical: true
          parameters:
            markerTypes: [ "FRAUD", "MORTGAGE_FRAUD" ]

    - phase: FINANCIAL
      stopPhaseOnFailure: false
      rules:
        - ruleId: CREDIT_SCORE_CHECK
          name: "Minimum Credit Score"
          critical: true
          parameters:
            minimumScore: 700      # mortgage needs higher score

        - ruleId: BANKRUPTCY_CHECK
          name: "Bankruptcy History"
          critical: true
          parameters:
            lookbackMonths: 84     # 7 years for mortgage
```

### Step 3 — Restart the application

```bash
./gradlew bootRun
```

The `JourneyConfigService` loads all `*.yml` files on startup. You'll see:

```
Loaded journey config: name=MORTGAGE version=1.0.0 phases=3 file=mortgage.yml
```

### Step 4 — Test the new journey

```bash
curl "http://localhost:8080/v1/eligibility/mortgage/CUST-123456" | jq .
```

---

## 8. How to Add a New Rule

> **Time required:** ~30 minutes including tests.

### Step 1 — Implement the evaluator

Create a new `@Component` class implementing `RuleEvaluator`:

```java
// src/main/java/com/api/eligibility/engine/evaluators/RuleEvaluators.java
// Add inside the RuleEvaluators class, or create a separate file

@Component
public static class PepCheckEvaluator implements RuleEvaluator {

    @Override
    public String getRuleId() { return "PEP_CHECK"; }

    @Override
    public RuleResult evaluate(RuleContext ctx) {
        // ctx.getRuleParameters() contains the parameters from the journey YAML
        // ctx.getCustomerId(), ctx.isHasFraudMarker(), etc. contain customer data
        
        // Example: call a downstream PEP service (inject via constructor)
        boolean isPep = /* call your service */ false;
        
        if (isPep) {
            return RuleResult.failed(getRuleId(), "PEP Check",
                    "Customer is a Politically Exposed Person");
        }
        return RuleResult.passed(getRuleId(), "PEP Check");
    }
}
```

### Step 2 — Add customer data field (if needed)

If your rule needs a new data point from a downstream service:

```java
// CustomerData.java — add the field
private boolean isPoliticallyExposedPerson;

// CustomerDataService.java — populate it
.isPoliticallyExposedPerson(pepServiceClient.check(customerId))

// RuleContext.java — expose it
private final boolean isPoliticallyExposedPerson;

// EligibilityRuleEngine.java — map it in buildRuleContext()
.isPoliticallyExposedPerson(customerData.isPoliticallyExposedPerson())
```

### Step 3 — Reference the rule in journey YAML(s)

```yaml
- phase: FRAUD
  rules:
    - ruleId: PEP_CHECK
      name: "PEP Screening"
      description: "Customer must not be a Politically Exposed Person"
      critical: true
      parameters: {}
```

### Step 4 — Write a unit test

```java
@Test
void pepCustomerIsIneligible() {
    // arrange: customer data with PEP flag
    // act: engine.evaluate(config, customer, correlationId)
    // assert: INELIGIBLE, PEP_CHECK FAILED
}
```

---

## 9. Sequence Diagram

```
Client          Controller        EligibilityService   JourneyConfigService   CustomerDataService   RuleEngine
  │                  │                    │                     │                      │                  │
  │ GET /v1/eligibility│                  │                     │                      │                  │
  │ /{journey}/{id}   │                  │                     │                      │                  │
  │─────────────────►│                  │                     │                      │                  │
  │                  │ checkEligibility()│                     │                      │                  │
  │                  │─────────────────►│                     │                      │                  │
  │                  │                  │  getJourneyConfig() │                      │                  │
  │                  │                  │────────────────────►│                      │                  │
  │                  │                  │  JourneyConfig      │                      │                  │
  │                  │                  │◄────────────────────│                      │                  │
  │                  │                  │                      │                      │                  │
  │                  │                  │       fetchCustomerData()                   │                  │
  │                  │                  │────────────────────────────────────────────►│                  │
  │                  │                  │       CustomerData                          │                  │
  │                  │                  │◄────────────────────────────────────────────│                  │
  │                  │                  │                      │                      │                  │
  │                  │                  │                    evaluate()               │                  │
  │                  │                  │─────────────────────────────────────────────────────────────►│
  │                  │                  │                      │     for each phase:  │                  │
  │                  │                  │                      │     for each rule:   │                  │
  │                  │                  │                      │     evaluator.evaluate(RuleContext)      │
  │                  │                  │                      │                      │                  │
  │                  │                  │                 EligibilityResponse         │                  │
  │                  │                  │◄─────────────────────────────────────────────────────────────│
  │                  │  EligibilityResponse                    │                      │                  │
  │                  │◄─────────────────│                     │                      │                  │
  │  200 OK + JSON   │                  │                     │                      │                  │
  │◄─────────────────│                  │                     │                      │                  │
```

---

## 10. Process Flow Diagram

```
                        ┌──────────────────────┐
                        │   API Request        │
                        │ GET /v1/eligibility/ │
                        │ {journey}/{customerId}│
                        └──────────┬───────────┘
                                   │
                        ┌──────────▼───────────┐
                        │ Load Journey Config   │
                        │ (YAML → JourneyConfig)│
                        └──────────┬───────────┘
                         journey   │  not found
                         found     │────────────► 404 JOURNEY_NOT_FOUND
                                   │
                        ┌──────────▼───────────┐
                        │ Fetch Customer Data   │
                        │ (profile/fraud/credit)│
                        └──────────┬───────────┘
                                   │
                        ┌──────────▼───────────┐
                        │  For each PHASE       │◄─────────────────┐
                        │  (in order)           │                  │
                        └──────────┬───────────┘                  │
                                   │                               │
                        ┌──────────▼───────────┐                  │
                        │  For each RULE        │◄──────────┐      │
                        │  in the phase         │           │      │
                        └──────────┬───────────┘           │      │
                                   │                        │      │
                        ┌──────────▼───────────┐           │      │
                        │ Lookup RuleEvaluator  │           │      │
                        │ by ruleId             │           │      │
                        └──────────┬───────────┘           │      │
                          found    │  not found             │      │
                                   │────────────► SKIPPED ──┘      │
                                   │                               │
                        ┌──────────▼───────────┐                  │
                        │  evaluator.evaluate() │                  │
                        │  (RuleContext)        │                  │
                        └──────────┬───────────┘                  │
                                   │                               │
              ┌────────────────────┼─────────────────────┐        │
              │ PASSED / WARNING   │ FAILED / SKIPPED     │        │
              │                    │                      │        │
    ┌─────────▼──────┐   ┌─────────▼──────┐              │        │
    │ Record PASSED  │   │  critical?     │              │        │
    │ Continue       │   └─────────┬──────┘              │        │
    └─────────┬──────┘      yes    │  no                 │        │
              │                    │    ┌────────────┐   │        │
              │          ┌─────────▼───►│ WARNING    │   │        │
              │          │         │    │ (non-block)│   │        │
              │          │         │    └────────────┘   │        │
              │          │   stopOnFirstFailure?          │        │
              │          │   or stopPhaseOnFailure?        │        │
              │          │                               │        │
              │     yes  │──────────────────────────────►│        │
              │          │                               │        │
              │     no   │                               │        │
              │          │ more rules? ──────────────────┘        │
              │          │                                         │
              └──────────┘  more phases? ──────────────────────────┘
                                   │ no more phases
                        ┌──────────▼───────────┐
                        │ Compute Final Status  │
                        │                       │
                        │ any critical FAILED?  │
                        │  yes → INELIGIBLE     │
                        │  no  → ELIGIBLE       │
                        └──────────┬───────────┘
                                   │
                        ┌──────────▼───────────┐
                        │   200 OK Response     │
                        │  {status, phases,     │
                        │   correlationId, ...} │
                        └──────────────────────┘
```

---

## 11. Configuration Reference

### `application.yml` — key settings

| Property | Default | Description |
|----------|---------|-------------|
| `server.port` | `8080` | HTTP port |
| `eligibility.journeys.config-path` | `classpath:journeys/` | Where journey YAMLs are scanned |
| `resilience4j.circuitbreaker.instances.customerService.*` | see yml | Circuit breaker config for downstream calls |
| `resilience4j.retry.instances.customerService.maxAttempts` | `3` | Retry attempts for downstream |
| `management.endpoints.web.exposure.include` | `health,info,prometheus,metrics` | Actuator endpoints |

### Journey YAML settings

| Field | Default | Description |
|-------|---------|-------------|
| `stopOnFirstFailure` | `false` | Stop evaluating all rules after the first critical failure |
| `allowPartialSuccess` | `false` | ELIGIBLE even if non-critical rules fail |
| `responseIncludeRuleDetails` | `true` | Include per-rule results in the response |
| `phase.stopPhaseOnFailure` | `false` | Stop the current phase (and all subsequent) on critical failure |
| `rule.critical` | `true` | Whether failure blocks eligibility |

---

## 12. Testing Guide

### Test pyramid

```
        ┌──────────────────────┐
        │  Integration Tests   │  EligibilityControllerTest (WebMvcTest slice)
        ├──────────────────────┤
        │    Unit Tests        │  EligibilityRuleEngineTest (pure JUnit, no Spring)
        └──────────────────────┘  Individual RuleEvaluator tests
```

### Stub customer IDs for testing

The `CustomerDataService` stub returns deterministic data based on the customerId:

| CustomerId contains | Behaviour |
|--------------------|-----------|
| `FRAUD` | Has active fraud marker |
| `SANCTION` | On sanctions list |
| `INELIGIBLE` | Low credit score (450), wrong country (US) |
| `NOTFOUND` | Customer does not exist |
| anything else | Standard eligible customer (score 720, GB, ACTIVE) |

### Example curl tests

```bash
# Eligible
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-123456"

# Fraud
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-FRAUD-001"

# Sanctions
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-SANCTION-001"

# Ineligible (low credit, wrong country)
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-INELIGIBLE-001"

# Not found
curl "http://localhost:8080/v1/eligibility/personal_loan/CUST-NOTFOUND-001"

# Unknown journey → 404
curl "http://localhost:8080/v1/eligibility/unknown_journey/CUST-001"

# Credit card journey
curl "http://localhost:8080/v1/eligibility/credit_card/CUST-123456"
```

---

## 13. Production Readiness Checklist

- [ ] Replace `CustomerDataService` stub with real HTTP clients (WebClient / RestClient)
- [ ] Add authentication (OAuth2 / mTLS) to the API endpoint
- [ ] Configure production `application-prod.yml` with real circuit-breaker thresholds
- [ ] Set up Prometheus + Grafana dashboards for `eligibility_check_total` and latency metrics
- [ ] Implement structured JSON logging (Logback + logstash-logback-encoder)
- [ ] Add distributed tracing (OpenTelemetry / Zipkin / Jaeger) — correlationId is already propagated
- [ ] Review and harden journey YAML files for each product
- [ ] Add rate limiting (Spring Cloud Gateway or Bucket4j)
- [ ] Define SLAs per journey (latency, availability)
- [ ] Add audit logging of eligibility decisions to a durable store

---

## 14. FAQ

**Q: Can the same rule appear in multiple journeys with different parameters?**  
A: Yes. Each journey YAML configures its own `parameters` block per rule. The same `CREDIT_SCORE_CHECK` evaluator can require 600 for personal loans and 700 for mortgages.

**Q: Can I disable a rule without deleting it from the YAML?**  
A: Set `critical: false` to make it non-blocking, or remove the rule entry. There is no `enabled: false` flag currently — it could be added to `RuleDefinition` if needed.

**Q: What happens if a downstream service is unavailable?**  
A: Resilience4j retries then opens the circuit breaker. The `CustomerDataService.fetchCustomerDataFallback` returns a safe object that will cause `CUSTOMER_EXISTS` to FAIL (INELIGIBLE). This is the safe default — no eligibility should be granted when data is unavailable.

**Q: Can journey configs be reloaded at runtime without a restart?**  
A: Not currently. The `@PostConstruct` loads configs once at startup. To support hot-reload, remove `@Cacheable` and add a `@Scheduled` refresh method, or expose an admin endpoint that calls `loadAllJourneys()`.

**Q: Is there a Drools migration path?**  
A: Yes. The `RuleEvaluator` interface is the seam. A `DroolsRuleEvaluator` could be implemented that delegates to a KIE session, registered alongside existing evaluators. The engine, service, and controller layers would be untouched.
