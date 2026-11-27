package com.company.promoengine.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.promoengine.domain.BundleComponent;
import com.company.promoengine.domain.Cart;
import com.company.promoengine.domain.CartItem;
import com.company.promoengine.domain.DiscountConfig;
import com.company.promoengine.domain.EvaluationResult;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import com.company.promoengine.domain.RuleStatus;
import com.company.promoengine.domain.RuleType;
import com.company.promoengine.domain.SpendTier;
import com.company.promoengine.domain.UserTier;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PromotionInteractionTest {
    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");
    private final DefaultPromotionEngine engine = new DefaultPromotionEngine();

    @Test
    void bundleConsumesOnlyRequiredUnitsAndLeavesRemainderEligibleForCategoryRule() {
        Cart cart = cart(List.of(
                item("LAPTOP", "LAPTOP", "100.00", 3),
                item("MOUSE", "ACCESSORIES", "10.00", 1)));
        PromotionRule bundle = rule("BUNDLE", RuleType.BUNDLE_FIXED_PRICE, 1, null, null,
                new RuleConditions(null, null, null, null, List.of(
                        new BundleComponent("LAPTOP", 1), new BundleComponent("MOUSE", 1))),
                new DiscountConfig(null, null, null, null, null, bd("90.00"), null));
        PromotionRule category = rule("LAPTOP10", RuleType.PERCENTAGE_OFF_CATEGORY, 2, null, null,
                new RuleConditions("LAPTOP", null, null, null, null),
                new DiscountConfig(bd("10"), null, null, null, null, null, null));

        EvaluationResult result = engine.evaluate(cart, List.of(bundle, category));

        assertEquals(bd("40.00"), result.totalDiscount());
        assertEquals(bd("270.00"), result.finalTotal());
        assertEquals(bd("38.18"), result.itemizedBreakdown().get(0).discount());
        assertEquals(bd("1.82"), result.itemizedBreakdown().get(1).discount());
        assertEquals(RuleStatus.APPLIED, result.auditTrail().get(0).status());
        assertEquals(RuleStatus.APPLIED, result.auditTrail().get(1).status());
    }

    @Test
    void categoryPercentageRoundsIndependentlyPerLine() {
        Cart cart = cart(List.of(item("A", "SMALL", "0.05", 1), item("B", "SMALL", "0.05", 1)));
        PromotionRule category = rule("SMALL10", RuleType.PERCENTAGE_OFF_CATEGORY, 1, null, null,
                new RuleConditions("SMALL", null, null, null, null),
                new DiscountConfig(bd("10"), null, null, null, null, null, null));

        EvaluationResult result = engine.evaluate(cart, List.of(category));

        assertEquals(bd("0.01"), result.itemizedBreakdown().get(0).discount());
        assertEquals(bd("0.01"), result.itemizedBreakdown().get(1).discount());
        assertEquals(bd("0.02"), result.totalDiscount());
    }

    @Test
    void nonStackableCartRuleOnlyDiscountsLinesNotReducedByItemRules() {
        Cart cart = cart(List.of(item("A", "A", "100.00", 1), item("B", "B", "100.00", 1)));
        PromotionRule itemDiscount = rule("ITEM", RuleType.PERCENTAGE_OFF_CATEGORY, 1, null, null,
                new RuleConditions("A", null, null, null, null),
                new DiscountConfig(bd("10"), null, null, null, null, null, null));
        PromotionRule cartDiscount = rule("CART", RuleType.CART_PERCENTAGE_OFF, 2, null, false,
                new RuleConditions(null, null, null, null, null),
                new DiscountConfig(bd("50"), null, null, null, null, null, null));

        EvaluationResult result = engine.evaluate(cart, List.of(itemDiscount, cartDiscount));

        assertEquals(bd("60.00"), result.totalDiscount());
        assertEquals(bd("140.00"), result.finalTotal());
        assertEquals(bd("60.00"), result.itemizedBreakdown().get(0).discount());
        assertEquals(bd("50.00"), result.itemizedBreakdown().get(1).discount());
    }

    @Test
    void buyXGetYMarksAffectedLineAsItemDiscountedForNonStackableCartRule() {
        Cart cart = cart(List.of(item("MUG", "KITCHEN", "10.00", 3), item("BOOK", "BOOKS", "100.00", 1)));
        PromotionRule buyX = rule("BUY", RuleType.BUY_X_GET_CHEAPEST_FREE, 1, null, null,
                new RuleConditions(null, List.of("MUG"), null, null, null),
                new DiscountConfig(null, null, 2, 1, null, null, null));
        PromotionRule cartDiscount = rule("CART", RuleType.CART_PERCENTAGE_OFF, 2, null, false,
                new RuleConditions(null, null, null, null, null),
                new DiscountConfig(bd("50"), null, null, null, null, null, null));

        EvaluationResult result = engine.evaluate(cart, List.of(buyX, cartDiscount));

        assertEquals(bd("50.00"), result.auditTrail().get(1).discountAmount());
        assertEquals(bd("70.00"), result.finalTotal());
        assertEquals(bd("10.00"), result.itemizedBreakdown().get(0).discount());
        assertEquals(bd("50.00"), result.itemizedBreakdown().get(1).discount());
    }

    @Test
    void failedRuleDoesNotClaimExclusiveGroup() {
        Cart cart = cart(List.of(item("A", "BOOKS", "100.00", 1)));
        PromotionRule noMatch = rule("A_FIRST", RuleType.PERCENTAGE_OFF_CATEGORY, 1, "BOOK_PROMOS", null,
                new RuleConditions("ELECTRONICS", null, null, null, null),
                new DiscountConfig(bd("10"), null, null, null, null, null, null));
        PromotionRule laterMatch = rule("B_SECOND", RuleType.PERCENTAGE_OFF_CATEGORY, 2, "BOOK_PROMOS", null,
                new RuleConditions("BOOKS", null, null, null, null),
                new DiscountConfig(bd("10"), null, null, null, null, null, null));

        EvaluationResult result = engine.evaluate(cart, List.of(noMatch, laterMatch));

        assertEquals(RuleStatus.SKIPPED, result.auditTrail().get(0).status());
        assertEquals(RuleStatus.APPLIED, result.auditTrail().get(1).status());
        assertEquals(bd("10.00"), result.totalDiscount());
    }

    @Test
    void spendsTierAgainstRunningSubtotalAfterItemDiscount() {
        Cart cart = cart(List.of(item("A", "A", "100.00", 1)));
        PromotionRule itemDiscount = rule("ITEM", RuleType.PERCENTAGE_OFF_CATEGORY, 1, null, null,
                new RuleConditions("A", null, null, null, null),
                new DiscountConfig(bd("20"), null, null, null, null, null, null));
        PromotionRule tier = rule("TIER", RuleType.TIERED_SPEND, 2, null, null,
                new RuleConditions(null, null, null, null, null),
                new DiscountConfig(null, null, null, null, null, null,
                        List.of(new SpendTier(bd("90.00"), null, bd("5.00")))));

        EvaluationResult result = engine.evaluate(cart, List.of(itemDiscount, tier));

        assertEquals(RuleStatus.SKIPPED, result.auditTrail().get(1).status());
        assertEquals(bd("80.00"), result.finalTotal());
        assertTrue(result.auditTrail().get(1).reason().contains("no spend tier qualifies"));
    }

    private static Cart cart(List<CartItem> items) {
        return new Cart("test-cart", "INR", NOW, UserTier.STANDARD, items, null, null);
    }

    private static CartItem item(String sku, String category, String unitPrice, int quantity) {
        return new CartItem(sku, category, bd(unitPrice), quantity);
    }

    private static PromotionRule rule(String id, RuleType type, int priority, String group,
                                       Boolean stackable, RuleConditions conditions, DiscountConfig config) {
        return new PromotionRule(id, id, type, priority, group, stackable,
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-12-31T23:59:59Z"),
                conditions, config);
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
