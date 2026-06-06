# Journey Configuration Schema Reference

This document is the authoritative reference for the journey YAML configuration format.
Every journey file under `src/main/resources/journeys/` must conform to this schema.

---

## File Naming

- File name: `<kebab-case-journey-name>.yml`
- Example: `personal-loan.yml`, `credit-card.yml`, `help-to-buy-isa.yml`
- The file name does not need to match `journey.name` — it's the `name` field that is used as the API path variable.

---

## Full Schema

```yaml
journey:
  name: string          # REQUIRED. Upper-snake-case. Matches the API path variable.
                        # E.g. PERSONAL_LOAN, CREDIT_CARD, MORTGAGE
  displayName: string   # REQUIRED. Human-readable name for logs and documentation.
  version: string       # REQUIRED. Semantic version of this config file. E.g. "1.0.0"
  description: string   # Optional. Free-text description.

  settings:
    stopOnFirstFailure: boolean       # Default: false
    # When true: stop evaluating ALL remaining rules and phases on the first
    # critical rule failure. Use for performance-critical paths where you only
    # need to know pass/fail, not which specific rules failed.

    allowPartialSuccess: boolean      # Default: false
    # When true: the final status is ELIGIBLE even if non-critical rules have
    # failed. Non-critical failures appear as WARNING in the phase breakdown.
    # Use when you want advisory checks that don't block the product application.

    responseIncludeRuleDetails: boolean   # Default: true
    # When true: the response includes the full phases[] breakdown with
    # per-rule outcomes. Set to false for lightweight responses where the
    # caller only needs the top-level ELIGIBLE/INELIGIBLE verdict.

  phases:
    - phase: string             # REQUIRED. Phase identifier. E.g. IDENTITY, FRAUD.
                                # Used in logs and the response breakdown.
                                # Convention: IDENTITY → FRAUD → RESIDENCY → FINANCIAL
                                #             → PRODUCT_ELIGIBILITY → CUSTOM_*
      description: string       # Optional.
      stopPhaseOnFailure: boolean   # Default: false
      # When true: if a critical rule in this phase fails, skip all remaining
      # rules in this phase AND all subsequent phases.
      # Use for IDENTITY phase where there's no point checking fraud if the
      # customer doesn't exist.

      rules:
        - ruleId: string        # REQUIRED. Must match a registered RuleEvaluator.getRuleId().
          name: string          # REQUIRED. Display name for logs and response.
          description: string   # Optional. Documents what this rule checks.
          critical: boolean     # Default: true
          # When true:  failure → INELIGIBLE (or stops evaluation if stopOnFirstFailure)
          # When false: failure → WARNING (non-blocking if allowPartialSuccess=true)

          parameters:           # Optional. Rule-specific key-value pairs.
            key: value          # Accessed via RuleContext.getIntParam(), getStringParam(), etc.
```

---

## Built-in Rule Reference

These are the rules provided out-of-the-box. Reference them by `ruleId` in any journey YAML.

### CUSTOMER_EXISTS
Verifies the customer record exists in the core system.

```yaml
- ruleId: CUSTOMER_EXISTS
  name: "Customer Existence Check"
  critical: true
  parameters: {}
```

No parameters.

---

### CUSTOMER_ACTIVE
Verifies the customer account is in an allowed status.

```yaml
- ruleId: CUSTOMER_ACTIVE
  name: "Customer Active Status"
  critical: true
  parameters:
    allowedStatuses: [ "ACTIVE" ]           # list of acceptable statuses
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `allowedStatuses` | `List<String>` | — | Required. E.g. `["ACTIVE"]` or `["ACTIVE","PENDING"]` |

---

### FRAUD_CHECK
Checks whether the customer has an active fraud marker of a configured type.

```yaml
- ruleId: FRAUD_CHECK
  name: "Fraud Marker Check"
  critical: true
  parameters:
    markerTypes: [ "FRAUD", "SUSPECTED_FRAUD" ]
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `markerTypes` | `List<String>` | `[]` | Fraud marker types that block this journey. If empty, any marker fails. |

---

### SANCTIONS_CHECK
Checks whether the customer appears on a sanctions list.

```yaml
- ruleId: SANCTIONS_CHECK
  name: "Sanctions Screening"
  critical: true
  parameters: {}
```

No parameters.

---

### RESIDENCY_CHECK
Checks the customer's country of residence against an allowlist.

```yaml
- ruleId: RESIDENCY_CHECK
  name: "UK Residency Check"
  critical: true
  parameters:
    allowedCountries: [ "GB" ]
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `allowedCountries` | `List<String>` | `[]` | ISO 3166-1 alpha-2 country codes. E.g. `["GB", "IE"]` |

---

### ADDRESS_VERIFIED
Checks whether the customer's address has been formally verified.

```yaml
- ruleId: ADDRESS_VERIFIED
  name: "Address Verification"
  critical: false              # usually non-critical — advisory only
  parameters: {}
```

No parameters. Recommended as `critical: false` (advisory check).

---

### CREDIT_SCORE_CHECK
Checks the customer's credit score against a configurable minimum threshold.

```yaml
- ruleId: CREDIT_SCORE_CHECK
  name: "Minimum Credit Score"
  critical: true
  parameters:
    minimumScore: 600
    scoreType: "INTERNAL"     # informational only — used in logging
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `minimumScore` | `int` | `600` | Minimum acceptable score |
| `scoreType` | `string` | — | Optional label for logging (INTERNAL, EXPERIAN, etc.) |

---

### EXISTING_DEBT_CHECK
Checks the customer's debt-to-income ratio.

```yaml
- ruleId: EXISTING_DEBT_CHECK
  name: "Existing Debt Ratio"
  critical: false
  parameters:
    maxDebtToIncomeRatio: 0.45
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `maxDebtToIncomeRatio` | `double` | `0.45` | Maximum acceptable DTI ratio (0.0–1.0) |

---

### BANKRUPTCY_CHECK
Checks for bankruptcy within a configurable lookback window.

```yaml
- ruleId: BANKRUPTCY_CHECK
  name: "Bankruptcy History Check"
  critical: true
  parameters:
    lookbackMonths: 72        # 6 years
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `lookbackMonths` | `int` | `72` | How many months to look back for a bankruptcy event |

---

### AGE_CHECK
Verifies the customer is within the minimum and maximum age bounds.

```yaml
- ruleId: AGE_CHECK
  name: "Age Check"
  critical: true
  parameters:
    minimumAge: 18
    maximumAge: 75
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `minimumAge` | `int` | `18` | Minimum age in years (inclusive) |
| `maximumAge` | `int` | `2147483647` | Maximum age in years (inclusive) |

---

### EXISTING_PRODUCT_CHECK
Checks the customer doesn't already hold the maximum allowed number of this product type.

```yaml
- ruleId: EXISTING_PRODUCT_CHECK
  name: "Existing Product Check"
  critical: true
  parameters:
    productType: "PERSONAL_LOAN"
    maxAllowed: 2
```

| Parameter | Type | Default | Description |
|-----------|------|---------|-------------|
| `productType` | `string` | `"this product"` | Product type label (used in failure message) |
| `maxAllowed` | `int` | `1` | Maximum number of this product the customer may already hold |

---

## Phase Naming Convention

Use these standard phase names for consistency across journeys:

| Phase | Purpose |
|-------|---------|
| `IDENTITY` | Customer existence, status, KYC |
| `FRAUD` | Fraud markers, sanctions, PEP screening |
| `RESIDENCY` | Country of residence, address verification |
| `FINANCIAL` | Credit score, debt ratio, bankruptcy |
| `PRODUCT_ELIGIBILITY` | Age, existing product holdings, product-specific rules |
| `CUSTOM_*` | Journey-specific phases, e.g. `CUSTOM_INCOME_VERIFICATION` |

---

## Validation Rules

- `journey.name` must be unique across all YAML files
- `phase` names within a journey must be unique
- `ruleId` values within a phase must be unique
- `ruleId` must reference a registered `RuleEvaluator` bean, or the rule will be SKIPPED at runtime
- At least one phase must be defined
- At least one rule must be defined per phase
