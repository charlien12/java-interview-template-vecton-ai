package com.company.promoengine.engine;

import com.company.promoengine.domain.DiscountConfig;
import com.company.promoengine.domain.Money;
import com.company.promoengine.domain.PromotionRule;
import com.company.promoengine.domain.RuleConditions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

final class RuleSupport {
    private RuleSupport() { }

    static boolean validPercentage(BigDecimal value) {
        return value != null && value.signum() > 0 && value.compareTo(Money.ONE_HUNDRED) <= 0;
    }

    static boolean positive(BigDecimal value) { return value != null && value.signum() > 0; }
    static boolean nonNegative(BigDecimal value) { return value != null && value.signum() >= 0; }
    static String percent(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
    static BigDecimal percentageOf(BigDecimal base, BigDecimal percentage) {
        if (base == null || percentage == null || base.signum() <= 0) return Money.ZERO;
        return base.multiply(percentage).divide(Money.ONE_HUNDRED, Money.SCALE, RoundingMode.HALF_UP)
                .min(base).setScale(Money.SCALE, RoundingMode.HALF_UP);
    }
    static boolean blank(String value) { return value == null || value.isBlank(); }

    static RuleConditions conditions(PromotionRule rule) { return rule.conditions(); }
    static DiscountConfig config(PromotionRule rule) { return rule.discountConfig(); }

    static List<UnitState> nonBundledUnits(LineState line) {
        return line.units().stream().filter(unit -> !unit.bundled()).toList();
    }

    static String missingConfig() { return "Skipped: missing conditions or discount configuration"; }
}
