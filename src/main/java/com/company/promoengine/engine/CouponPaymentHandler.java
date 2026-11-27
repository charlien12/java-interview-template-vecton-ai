package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import com.company.promoengine.domain.RuleType;
import java.math.BigDecimal;
import java.util.List;

final class CouponPaymentHandler implements RuleHandler {
    @Override public RuleType supportedType() { return RuleType.COUPON_PAYMENT_OFF; }

    @Override
    public String configurationError(PromotionRule rule) {
        RuleConditions conditions = RuleSupport.conditions(rule);
        var config = RuleSupport.config(rule);
        if (conditions == null || RuleSupport.blank(conditions.couponCode())) return "Skipped: couponCode is required";
        if (config == null) return RuleSupport.missingConfig();
        boolean percentage = RuleSupport.validPercentage(config.percentage());
        boolean amount = RuleSupport.positive(config.amount());
        if (percentage == amount) return "Skipped: exactly one valid percentage or amount is required";
        if (config.percentage() != null && !percentage) return "Skipped: percentage must be greater than 0 and at most 100";
        if (config.amount() != null && !amount) return "Skipped: amount must be greater than 0";
        return null;
    }

    @Override
    public RulePlan evaluate(PromotionRule rule, CartState state) {
        RuleConditions conditions = rule.conditions();
        String cartCoupon = state.cart().couponCode();
        if (cartCoupon == null || !cartCoupon.equalsIgnoreCase(conditions.couponCode())) {
            return RulePlan.skipped("Skipped: coupon code does not match");
        }
        String requiredPayment = conditions.paymentMethod();
        if (!RuleSupport.blank(requiredPayment)) {
            String cartPayment = state.cart().paymentMethod();
            if (cartPayment == null || !cartPayment.equalsIgnoreCase(requiredPayment)) {
                return RulePlan.skipped("Skipped: payment method does not match");
            }
        }
        List<LineState> eligible = state.eligibleCartLines(rule.stackableWithItemPromos());
        BigDecimal base = eligible.stream().map(LineState::currentPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
        if (base.signum() == 0) return RulePlan.skipped("Skipped: no eligible cart subtotal remains");

        BigDecimal discount;
        String benefit;
        if (rule.discountConfig().percentage() != null) {
            BigDecimal percentage = rule.discountConfig().percentage();
            discount = RuleSupport.percentageOf(base, percentage);
            benefit = RuleSupport.percent(percentage) + "%";
        } else {
            discount = rule.discountConfig().amount().min(base).setScale(2);
            benefit = Money.format(discount);
        }
        if (discount.signum() == 0) return RulePlan.skipped("Skipped: coupon discount computes to 0.00");
        String paymentText = RuleSupport.blank(requiredPayment) ? "" : " via " + requiredPayment;
        String reason = "Applied: " + benefit + " coupon " + conditions.couponCode() + paymentText
                + " off cart (running subtotal " + Money.format(base) + ")";
        return CartRuleSupport.plan(discount, reason, eligible);
    }
}
