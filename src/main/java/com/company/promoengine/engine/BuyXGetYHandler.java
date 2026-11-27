package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import com.company.promoengine.domain.RuleType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class BuyXGetYHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.BUY_X_GET_CHEAPEST_FREE; }

    @Override
    public String configurationError(PromotionRule rule) {
        RuleConditions conditions = RuleSupport.conditions(rule);
        var config = RuleSupport.config(rule);
        if (conditions == null || conditions.skus() == null || conditions.skus().isEmpty()
                || conditions.skus().stream().anyMatch(RuleSupport::blank)) {
            return "Skipped: one or more non-blank SKUs are required";
        }
        if (config == null || config.buyQuantity() == null || config.buyQuantity() < 1
                || config.freeQuantity() == null || config.freeQuantity() < 1) {
            return "Skipped: buyQuantity and freeQuantity must both be at least 1";
        }
        return null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        Set<String> skus = rule.conditions().skus().stream().collect(Collectors.toSet());
        List<UnitState> pool = state.lines().stream()
                .filter(line -> skus.contains(line.item().sku()))
                .flatMap(line -> RuleSupport.nonBundledUnits(line).stream())
                .sorted(Comparator.comparing(UnitState::currentPrice)
                        .thenComparingInt(unit -> unit.line().index())
                        .thenComparingInt(UnitState::index))
                .toList();
        long groupSize = (long) rule.discountConfig().buyQuantity() + rule.discountConfig().freeQuantity();
        long groups = pool.size() / groupSize;
        int freeUnits = Math.toIntExact(groups * rule.discountConfig().freeQuantity());
        if (freeUnits == 0) {
            return RulePlan.skipped("Skipped: not enough eligible units to complete a buy-X-get-Y group");
        }
        List<UnitState> selected = pool.subList(0, freeUnits);
        BigDecimal discount = selected.stream().map(UnitState::currentPrice)
                .reduce(Money.ZERO, BigDecimal::add).setScale(2);
        if (discount.signum() == 0) return RulePlan.skipped("Skipped: free units have no remaining value");
        Map<LineState, List<UnitState>> selectedByLine = new LinkedHashMap<>();
        selected.forEach(unit -> selectedByLine.computeIfAbsent(unit.line(), ignored -> new ArrayList<>()).add(unit));
        String reason = "Applied: buy " + rule.discountConfig().buyQuantity() + " get "
                + rule.discountConfig().freeQuantity() + " cheapest free (" + freeUnits + " unit"
                + (freeUnits == 1 ? "" : "s") + " free)";
        return RulePlan.ready(discount, reason, () -> selectedByLine.forEach((line, units) -> {
            BigDecimal lineGrant = units.stream().map(UnitState::currentPrice)
                    .reduce(Money.ZERO, BigDecimal::add).setScale(2);
            line.applyDiscount(lineGrant, units, true);
        }));
    }
}
