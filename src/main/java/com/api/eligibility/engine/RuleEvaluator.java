package com.api.eligibility.engine;

import com.api.eligibility.model.rules.RuleContext;
import com.api.eligibility.model.rules.RuleResult;

/**
 * Contract for all eligibility rule evaluators.
 *
 * <h2>Implementing a new rule</h2>
 * <ol>
 *   <li>Create a class implementing this interface, annotate with {@code @Component}.</li>
 *   <li>Return a unique {@code ruleId} string from {@link #getRuleId()}. This must match
 *       the {@code ruleId} used in journey YAML configs.</li>
 *   <li>Implement {@link #evaluate(RuleContext)} — return {@link RuleResult#passed},
 *       {@link RuleResult#failed}, {@link RuleResult#skipped}, or
 *       {@link RuleResult#warning}.</li>
 *   <li>Reference the new {@code ruleId} in any journey YAML to activate the rule.</li>
 * </ol>
 *
 * <p>Rule parameters defined in the journey YAML are available via
 * {@link RuleContext#getRuleParameters()} and the typed convenience accessors
 * such as {@link RuleContext#getIntParam(String, int)}.
 *
 * <h2>Example skeleton</h2>
 * <pre>{@code
 * @Component
 * public class MyNewRuleEvaluator implements RuleEvaluator {
 *
 *     @Override
 *     public String getRuleId() {
 *         return "MY_NEW_RULE";
 *     }
 *
 *     @Override
 *     public RuleResult evaluate(RuleContext ctx) {
 *         int threshold = ctx.getIntParam("threshold", 100);
 *         if (ctx.getCreditScore() >= threshold) {
 *             return RuleResult.passed(getRuleId(), "My New Rule");
 *         }
 *         return RuleResult.failed(getRuleId(), "My New Rule",
 *                 "Score %d is below threshold %d".formatted(ctx.getCreditScore(), threshold));
 *     }
 * }
 * }</pre>
 */
public interface RuleEvaluator {

    /**
     * Returns the unique identifier for this rule.
     *
     * <p>Must be a stable, upper-snake-case string such as {@code FRAUD_CHECK}.
     * This value is used as the key when the engine looks up evaluators by ruleId.
     */
    String getRuleId();

    /**
     * Evaluates the rule against the supplied context.
     *
     * @param context all customer data and rule parameters needed for evaluation
     * @return the rule outcome — never {@code null}
     */
    RuleResult evaluate(RuleContext context);
}
