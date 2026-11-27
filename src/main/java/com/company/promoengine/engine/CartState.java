package com.company.promoengine.engine;

import com.company.promoengine.domain.Cart;
import com.company.promoengine.domain.Money;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Per-evaluation mutable state. It is created for each request and never retained by Spring. */
final class CartState {
    private final Cart cart;
    private final List<LineState> lines;

    CartState(Cart cart) {
        this.cart = cart;
        this.lines = new ArrayList<>(cart.items().size());
        for (int i = 0; i < cart.items().size(); i++) {
            lines.add(new LineState(i, cart.items().get(i)));
        }
    }

    Cart cart() { return cart; }
    List<LineState> lines() { return lines; }

    BigDecimal subtotal(Predicate<LineState> selector) {
        return lines.stream().filter(selector).map(LineState::currentPrice)
                .reduce(Money.ZERO, BigDecimal::add).setScale(2);
    }

    List<LineState> eligibleCartLines(Boolean stackableWithItemPromos) {
        if (!Boolean.FALSE.equals(stackableWithItemPromos)) return List.copyOf(lines);
        return lines.stream().filter(line -> !line.itemDiscounted()).toList();
    }
}
