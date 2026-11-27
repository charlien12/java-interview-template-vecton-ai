package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import java.math.BigDecimal;

/** A side-effect-free promotion calculation plus the state mutation to commit if it wins. */
record RulePlan(BigDecimal discount, String reason, Runnable apply) {
    static RulePlan skipped(String reason) {
        return new RulePlan(Money.ZERO, reason, () -> { });
    }

    static RulePlan ready(BigDecimal discount, String reason, Runnable apply) {
        return new RulePlan(Money.of(discount), reason, apply);
    }
}
