package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleType;
import java.math.BigDecimal;
import java.util.List;

final class CartPercentageHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.CART_PERCENTAGE_OFF; }

    @Override
    public String configurationError(PromotionRule rule) {
        var config = RuleSupport.config(rule);
        return config == null || !RuleSupport.validPercentage(config.percentage())
                ? "Skipped: percentage must be greater than 0 and at most 100" : null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        List<LineState> eligible = state.eligibleCartLines(rule.stackableWithItemPromos());
        BigDecimal base = eligible.stream().map(LineState::currentPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
        if (base.signum() == 0) return RulePlan.skipped("Skipped: no eligible cart subtotal remains");
        BigDecimal percentage = rule.discountConfig().percentage();
        BigDecimal discount = RuleSupport.percentageOf(base, percentage);
        if (discount.signum() == 0) return RulePlan.skipped("Skipped: percentage discount rounds to 0.00");
        String reason = "Applied: " + RuleSupport.percent(percentage) + "% off cart (running subtotal " + Money.format(base) + ")";
        return CartRuleSupport.plan(discount, reason, eligible);
    }
}
