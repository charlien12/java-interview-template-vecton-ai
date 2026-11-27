package com.company.promoengine.engine;

import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleType;

/** Package-private strategy contract for an individual promotion type. */
interface RuleHandler {
    RuleType supportedType();
    /** Returns null when configuration is valid, otherwise a human-readable skip reason. */
    String configurationError(PromotionRule rule);
    RulePlan evaluate(PromotionRule rule, CartState state);
}
