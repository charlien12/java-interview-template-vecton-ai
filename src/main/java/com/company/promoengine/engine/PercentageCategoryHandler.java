package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import com.company.promoengine.domain.RuleType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class PercentageCategoryHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.PERCENTAGE_OFF_CATEGORY; }

    @Override
    public String configurationError(PromotionRule rule) {
        RuleConditions conditions = RuleSupport.conditions(rule);
        var config = RuleSupport.config(rule);
        if (conditions == null || RuleSupport.blank(conditions.category())) return "Skipped: category is required";
        if (config == null || !RuleSupport.validPercentage(config.percentage())) {
            return "Skipped: percentage must be greater than 0 and at most 100";
        }
        if (config.maxDiscountAmount() != null && !RuleSupport.positive(config.maxDiscountAmount())) {
            return "Skipped: maxDiscountAmount must be greater than 0";
        }
        return null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        String category = rule.conditions().category();
        BigDecimal percentage = rule.discountConfig().percentage();
        List<LineState> matching = state.lines().stream()
                .filter(line -> category.equals(line.item().category())).toList();
        if (matching.isEmpty()) return RulePlan.skipped("Skipped: no items in category " + category);

        List<LineState> eligibleLines = new ArrayList<>();
        List<BigDecimal> uncapped = new ArrayList<>();
        boolean hasEligibleBase = false;
        for (LineState line : matching) {
            List<UnitState> eligibleUnits = RuleSupport.nonBundledUnits(line);
            BigDecimal base = line.eligiblePrice(eligibleUnits);
            if (base.signum() <= 0) continue;
            hasEligibleBase = true;
            BigDecimal discount = RuleSupport.percentageOf(base, percentage);
            if (discount.signum() > 0) {
                eligibleLines.add(line);
                uncapped.add(discount);
            }
        }
        if (eligibleLines.isEmpty()) {
            return RulePlan.skipped(hasEligibleBase
                    ? "Skipped: category percentage discount rounds to 0.00"
                    : "Skipped: no eligible non-bundled value in category " + category);
        }

        BigDecimal total = uncapped.stream().reduce(Money.ZERO, BigDecimal::add);
        BigDecimal cap = rule.discountConfig().maxDiscountAmount();
        List<BigDecimal> grants = uncapped;
        if (cap != null && total.compareTo(cap) > 0) {
            grants = PennyAllocator.allocate(cap, uncapped);
            total = cap.min(total).setScale(2);
        }
        Map<LineState, BigDecimal> grantByLine = new LinkedHashMap<>();
        for (int i = 0; i < eligibleLines.size(); i++) {
            if (grants.get(i).signum() > 0) grantByLine.put(eligibleLines.get(i), grants.get(i));
        }
        BigDecimal finalDiscount = total;
        String reason = "Applied: " + RuleSupport.percent(percentage) + "% off category " + category;
        return RulePlan.ready(finalDiscount, reason, () -> grantByLine.forEach((line, amount) ->
                line.applyDiscount(amount, RuleSupport.nonBundledUnits(line), true)));
    }
}
