package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleType;
import com.company.promoengine.domain.SpendTier;
import java.math.BigDecimal;
import java.util.List;

final class TieredSpendHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.TIERED_SPEND; }

    @Override
    public String configurationError(PromotionRule rule) {
        var config = RuleSupport.config(rule);
        if (config == null || config.tiers() == null || config.tiers().isEmpty()) {
            return "Skipped: at least one spend tier is required";
        }
        for (SpendTier tier : config.tiers()) {
            if (tier == null || !RuleSupport.nonNegative(tier.minSubtotal())) {
                return "Skipped: each tier needs a non-negative minSubtotal";
            }
            boolean percentage = RuleSupport.validPercentage(tier.percentage());
            boolean amount = RuleSupport.positive(tier.amount());
            if (percentage == amount) {
                return "Skipped: each tier must have exactly one valid percentage or amount";
            }
            if (tier.percentage() != null && !percentage) {
                return "Skipped: tier percentage must be greater than 0 and at most 100";
            }
            if (tier.amount() != null && !amount) return "Skipped: tier amount must be greater than 0";
        }
        return null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        List<LineState> eligible = state.eligibleCartLines(rule.stackableWithItemPromos());
        BigDecimal base = eligible.stream().map(LineState::currentPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
        if (base.signum() == 0) return RulePlan.skipped("Skipped: no eligible cart subtotal remains");
        SpendTier selected = null;
        for (SpendTier tier : rule.discountConfig().tiers()) {
            if (tier.minSubtotal().compareTo(base) <= 0
                    && (selected == null || tier.minSubtotal().compareTo(selected.minSubtotal()) > 0)) {
                selected = tier; // Same threshold deliberately retains the earlier tier.
            }
        }
        if (selected == null) return RulePlan.skipped("Skipped: no spend tier qualifies for eligible subtotal " + Money.format(base));
        BigDecimal discount = selected.percentage() != null
                ? RuleSupport.percentageOf(base, selected.percentage())
                : selected.amount().min(base).setScale(2);
        if (discount.signum() == 0) return RulePlan.skipped("Skipped: selected spend tier computes a 0.00 discount");
        String benefit = selected.percentage() != null
                ? RuleSupport.percent(selected.percentage()) + "%" : Money.format(discount);
        String reason = "Applied: spend tier >= " + Money.format(selected.minSubtotal()) + " grants "
                + benefit + " off cart (running subtotal " + Money.format(base) + ")";
        return CartRuleSupport.plan(discount, reason, eligible);
    }
}
