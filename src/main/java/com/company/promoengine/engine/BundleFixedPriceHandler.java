package com.company.promoengine.engine;

import com.company.promoengine.domain.BundleComponent;
import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import com.company.promoengine.domain.RuleType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class BundleFixedPriceHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.BUNDLE_FIXED_PRICE; }

    @Override
    public String configurationError(PromotionRule rule) {
        RuleConditions conditions = RuleSupport.conditions(rule);
        var config = RuleSupport.config(rule);
        if (conditions == null || conditions.components() == null || conditions.components().isEmpty()) {
            return "Skipped: bundle components are required";
        }
        if (conditions.components().stream().anyMatch(c -> c == null || RuleSupport.blank(c.sku()) || c.quantity() < 1)) {
            return "Skipped: each bundle component needs a non-blank SKU and quantity of at least 1";
        }
        long distinct = conditions.components().stream().map(BundleComponent::sku).distinct().count();
        if (distinct != conditions.components().size()) return "Skipped: bundle component SKUs must be unique";
        if (config == null || !RuleSupport.nonNegative(config.bundlePrice())) {
            return "Skipped: bundlePrice must be greater than or equal to 0";
        }
        return null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        List<BundleComponent> components = rule.conditions().components();
        int bundleCount = Integer.MAX_VALUE;
        Map<BundleComponent, List<UnitState>> eligibleByComponent = new LinkedHashMap<>();
        for (BundleComponent component : components) {
            List<UnitState> units = state.lines().stream()
                    .filter(line -> component.sku().equals(line.item().sku()))
                    .flatMap(line -> RuleSupport.nonBundledUnits(line).stream())
                    .toList();
            eligibleByComponent.put(component, units);
            bundleCount = Math.min(bundleCount, units.size() / component.quantity());
        }
        if (bundleCount <= 0 || bundleCount == Integer.MAX_VALUE) {
            return RulePlan.skipped("Skipped: cart does not contain a complete bundle");
        }

        Map<LineState, List<UnitState>> consumedByLine = new LinkedHashMap<>();
        BigDecimal componentValue = Money.ZERO;
        for (BundleComponent component : components) {
            int consumeCount = component.quantity() * bundleCount;
            List<UnitState> consumed = eligibleByComponent.get(component).subList(0, consumeCount);
            for (UnitState unit : consumed) {
                consumedByLine.computeIfAbsent(unit.line(), ignored -> new ArrayList<>()).add(unit);
                componentValue = componentValue.add(unit.currentPrice());
            }
        }
        componentValue = componentValue.setScale(2);
        BigDecimal bundleTotal = rule.discountConfig().bundlePrice()
                .multiply(BigDecimal.valueOf(bundleCount)).setScale(2);
        BigDecimal savings = componentValue.subtract(bundleTotal).setScale(2);
        if (savings.signum() <= 0) {
            return RulePlan.skipped("Skipped: bundle price does not produce a positive saving against current component value");
        }

        List<LineState> lines = new ArrayList<>(consumedByLine.keySet());
        List<BigDecimal> lineWeights = lines.stream()
                .map(line -> line.eligiblePrice(consumedByLine.get(line))).toList();
        List<BigDecimal> lineGrants = PennyAllocator.allocate(savings, lineWeights);
        Map<LineState, BigDecimal> grantByLine = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) grantByLine.put(lines.get(i), lineGrants.get(i));

        String reason = "Applied: " + bundleCount + " x bundle at " + Money.format(rule.discountConfig().bundlePrice())
                + " saving " + Money.format(savings) + " on component value " + Money.format(componentValue);
        return RulePlan.ready(savings, reason, () -> {
            grantByLine.forEach((line, amount) -> line.applyDiscount(amount, consumedByLine.get(line), true));
            consumedByLine.values().forEach(units -> units.forEach(UnitState::markBundled));
        });
    }
}
