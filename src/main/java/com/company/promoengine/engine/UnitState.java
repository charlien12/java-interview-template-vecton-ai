package com.company.promoengine.engine;

import java.math.BigDecimal;

/** Mutable price/state for one physical unit in a cart line. */
final class UnitState {
    private final LineState line;
    private final int index;
    private BigDecimal currentPrice;
    private boolean bundled;

    UnitState(LineState line, int index, BigDecimal initialPrice) {
        this.line = line;
        this.index = index;
        this.currentPrice = initialPrice;
    }

    LineState line() { return line; }
    int index() { return index; }
    BigDecimal currentPrice() { return currentPrice; }
    boolean bundled() { return bundled; }
    void markBundled() { bundled = true; }

    void reduceBy(BigDecimal discount) {
        if (discount == null || discount.signum() <= 0) return;
        BigDecimal safeDiscount = discount.min(currentPrice);
        currentPrice = currentPrice.subtract(safeDiscount).setScale(2);
    }
}
