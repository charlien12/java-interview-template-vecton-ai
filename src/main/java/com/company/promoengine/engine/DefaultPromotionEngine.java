package com.company.promoengine.engine;

import com.company.promoengine.domain.AuditEntry;
import com.company.promoengine.domain.Cart;
import com.company.promoengine.domain.EvaluationResult;
import com.company.promoengine.domain.ItemizedLine;
import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Stateless orchestrator for the deterministic, sequential promotion evaluation pass. */
@Component
public class DefaultPromotionEngine implements PromotionEngine {
    private final RuleHandlerRegistry handlerRegistry;

    public DefaultPromotionEngine() {
        this.handlerRegistry = new RuleHandlerRegistry(List.of(
                new PercentageCategoryHandler(),
                new BuyXGetYHandler(),
                new BundleFixedPriceHandler(),
                new TieredSpendHandler(),
                new CartPercentageHandler(),
                new CouponPaymentHandler()));
    }

    @Override
    public EvaluationResult evaluate(Cart cart, List<PromotionRule> promotions) {
        Objects.requireNonNull(cart, "cart");
        Objects.requireNonNull(promotions, "promotions");

        CartState state = new CartState(cart);
        BigDecimal originalSubtotal = state.lines().stream()
                .map(LineState::originalExtendedPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
        List<IndexedRule> orderedRules = new ArrayList<>(promotions.size());
        for (int i = 0; i < promotions.size(); i++) orderedRules.add(new IndexedRule(promotions.get(i), i));
        orderedRules.sort(Comparator
                .comparingInt((IndexedRule entry) -> entry.rule().priority())
                .thenComparing(entry -> entry.rule().id() == null ? "" : entry.rule().id())
                .thenComparingInt(IndexedRule::index));

        Set<String> claimedExclusiveGroups = new HashSet<>();
        List<AuditEntry> audit = new ArrayList<>(promotions.size());
        for (IndexedRule indexed : orderedRules) {
            PromotionRule rule = indexed.rule();
            String skipReason = gatekeeperReason(rule, cart, claimedExclusiveGroups);
            if (skipReason != null) {
                audit.add(skipped(rule, skipReason));
                continue;
            }

            RuleHandler handler = handlerRegistry.find(rule.type());
            if (handler == null) {
                audit.add(skipped(rule, "Skipped: unsupported promotion rule type"));
                continue;
            }
            String configurationError = handler.configurationError(rule);
            if (configurationError != null) {
                audit.add(skipped(rule, configurationError));
                continue;
            }

            RulePlan plan = handler.evaluate(rule, state);
            if (plan == null || plan.discount() == null || plan.discount().signum() <= 0) {
                String reason = plan == null ? "Skipped: rule could not be evaluated"
                        : nonBlankReason(plan.reason(), "Skipped: computed discount is 0.00");
                audit.add(skipped(rule, reason));
                continue;
            }

            plan.apply().run();
            if (!isBlank(rule.exclusiveGroup())) claimedExclusiveGroups.add(rule.exclusiveGroup());
            audit.add(new AuditEntry(rule.id(), rule.name(), rule.type(), RuleStatus.APPLIED,
                    Money.of(plan.discount()), nonBlankReason(plan.reason(), "Applied promotion")));
        }

        List<ItemizedLine> itemized = state.lines().stream().map(LineState::toItemizedLine).toList();
        BigDecimal finalTotal = itemized.stream().map(ItemizedLine::finalExtendedPrice)
                .reduce(Money.ZERO, BigDecimal::add).setScale(2);
        BigDecimal totalDiscount = originalSubtotal.subtract(finalTotal).setScale(2);

        return new EvaluationResult(cart.cartId(), cart.currency(), originalSubtotal,
                totalDiscount, finalTotal, itemized, audit);
    }

    private static String gatekeeperReason(PromotionRule rule, Cart cart, Set<String> claimedGroups) {
        if (rule == null) return "Skipped: promotion rule is missing";
        if (rule.validFrom() != null && rule.validTo() != null && rule.validFrom().isAfter(rule.validTo())) {
            return "Skipped: validity window is inverted (validFrom is after validTo)";
        }
        if (cart.evaluationTimestamp() == null
                || (rule.validFrom() != null && cart.evaluationTimestamp().isBefore(rule.validFrom()))
                || (rule.validTo() != null && cart.evaluationTimestamp().isAfter(rule.validTo()))) {
            return "Skipped: evaluationTimestamp " + cart.evaluationTimestamp()
                    + " outside validity window [" + rule.validFrom() + ", " + rule.validTo() + "]";
        }
        if (!isBlank(rule.exclusiveGroup()) && claimedGroups.contains(rule.exclusiveGroup())) {
            return "Skipped: exclusive group " + rule.exclusiveGroup() + " was already claimed";
        }
        return null;
    }

    private static AuditEntry skipped(PromotionRule rule, String reason) {
        return new AuditEntry(rule == null ? null : rule.id(), rule == null ? null : rule.name(),
                rule == null ? null : rule.type(), RuleStatus.SKIPPED, Money.ZERO,
                nonBlankReason(reason, "Skipped: promotion was not applied"));
    }

    private static String nonBlankReason(String reason, String fallback) {
        return reason == null || reason.isBlank() ? fallback : reason;
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }

    private record IndexedRule(PromotionRule rule, int index) { }
}
