package com.company.promoengine.engine;

import com.company.promoengine.domain.CartItem;
import com.company.promoengine.domain.ItemizedLine;
import com.company.promoengine.domain.Money;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Mutable state for one original cart line; output order always follows input order. */
final class LineState {
    private final int index;
    private final CartItem item;
    private final BigDecimal originalExtendedPrice;
    private final List<UnitState> units;
    private boolean itemDiscounted;

    LineState(int index, CartItem item) {
        this.index = index;
        this.item = item;
        this.originalExtendedPrice = Money.extended(item.unitPrice(), item.quantity());
        this.units = new ArrayList<>(item.quantity());
        for (int i = 0; i < item.quantity(); i++) {
            units.add(new UnitState(this, i, Money.of(item.unitPrice())));
        }
    }

    int index() { return index; }
    CartItem item() { return item; }
    List<UnitState> units() { return units; }
    boolean itemDiscounted() { return itemDiscounted; }
    BigDecimal originalExtendedPrice() { return originalExtendedPrice; }

    BigDecimal currentPrice() {
        return units.stream().map(UnitState::currentPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
    }

    BigDecimal eligiblePrice(List<UnitState> eligibleUnits) {
        return eligibleUnits.stream().map(UnitState::currentPrice).reduce(Money.ZERO, BigDecimal::add).setScale(2);
    }

    /** Applies one line grant to the supplied units, splitting cents proportionally. */
    void applyDiscount(BigDecimal amount, List<UnitState> eligibleUnits, boolean itemLevel) {
        if (amount == null || amount.signum() <= 0 || eligibleUnits.isEmpty()) return;
        List<BigDecimal> weights = eligibleUnits.stream().map(UnitState::currentPrice).toList();
        List<BigDecimal> allocations = PennyAllocator.allocate(amount, weights);
        boolean changed = false;
        for (int i = 0; i < eligibleUnits.size(); i++) {
            BigDecimal allocation = allocations.get(i);
            if (allocation.signum() > 0) {
                eligibleUnits.get(i).reduceBy(allocation);
                changed = true;
            }
        }
        if (itemLevel && changed) itemDiscounted = true;
    }

    void applyDiscountToAll(BigDecimal amount, boolean itemLevel) {
        applyDiscount(amount, units, itemLevel);
    }

    ItemizedLine toItemizedLine() {
        BigDecimal current = currentPrice();
        BigDecimal discount = originalExtendedPrice.subtract(current).setScale(2);
        return new ItemizedLine(
                item.sku(), item.category(), item.quantity(), Money.of(item.unitPrice()),
                originalExtendedPrice, discount, current);
    }
}
