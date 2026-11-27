package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import java.math.BigDecimal;
import java.util.List;

final class CartRuleSupport {
    private CartRuleSupport() { }

    static RulePlan plan(BigDecimal discount, String reason, List<LineState> eligibleLines) {
        List<BigDecimal> weights = eligibleLines.stream().map(LineState::currentPrice).toList();
        List<BigDecimal> grants = PennyAllocator.allocate(discount, weights);
        return RulePlan.ready(discount, reason, () -> {
            for (int i = 0; i < eligibleLines.size(); i++) {
                if (grants.get(i).signum() > 0) eligibleLines.get(i).applyDiscountToAll(grants.get(i), false);
            }
        });
    }
}
