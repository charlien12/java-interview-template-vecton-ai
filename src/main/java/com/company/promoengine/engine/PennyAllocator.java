package com.company.promoengine.engine;

import com.company.promoengine.domain.Money;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Largest-remainder (Hamilton) allocation of integer cents, stable by input order. */
final class PennyAllocator {
    private PennyAllocator() { }

    static List<BigDecimal> allocate(BigDecimal requestedAmount, List<BigDecimal> weights) {
        List<BigDecimal> zeroes = new ArrayList<>(weights.size());
        for (int i = 0; i < weights.size(); i++) zeroes.add(Money.ZERO);
        if (requestedAmount == null || requestedAmount.signum() <= 0 || weights.isEmpty()) return zeroes;

        List<BigInteger> weightCents = weights.stream()
                .map(w -> w == null || w.signum() <= 0
                        ? BigInteger.ZERO : Money.of(w).movePointRight(2).toBigIntegerExact())
                .toList();
        BigInteger totalWeight = weightCents.stream().reduce(BigInteger.ZERO, BigInteger::add);
        if (totalWeight.signum() == 0) return zeroes;

        BigInteger requestedCents = Money.of(requestedAmount).movePointRight(2).toBigIntegerExact();
        BigInteger grantCents = requestedCents.min(totalWeight);
        BigInteger allocated = BigInteger.ZERO;
        List<Share> shares = new ArrayList<>(weights.size());

        for (int i = 0; i < weightCents.size(); i++) {
            BigInteger weight = weightCents.get(i);
            BigInteger[] division = grantCents.multiply(weight).divideAndRemainder(totalWeight);
            BigInteger floor = division[0].min(weight);
            shares.add(new Share(i, floor, division[1], weight));
            allocated = allocated.add(floor);
        }

        BigInteger penniesLeft = grantCents.subtract(allocated);
        List<Share> ranked = shares.stream()
                .sorted(Comparator.comparing(Share::remainder).reversed().thenComparingInt(Share::index))
                .toList();
        int cursor = 0;
        while (penniesLeft.signum() > 0 && !ranked.isEmpty()) {
            Share share = ranked.get(cursor % ranked.size());
            if (share.cents.compareTo(share.weightCents) < 0) {
                share.cents = share.cents.add(BigInteger.ONE);
                penniesLeft = penniesLeft.subtract(BigInteger.ONE);
            }
            cursor++;
            if (cursor > ranked.size() * 2 && penniesLeft.signum() > 0) break;
        }

        List<BigDecimal> result = new ArrayList<>(weights.size());
        for (Share share : shares) result.add(new BigDecimal(share.cents, 2));
        return List.copyOf(result);
    }

    private static final class Share {
        private final int index;
        private BigInteger cents;
        private final BigInteger remainder;
        private final BigInteger weightCents;

        private Share(int index, BigInteger cents, BigInteger remainder, BigInteger weightCents) {
            this.index = index;
            this.cents = cents;
            this.remainder = remainder;
            this.weightCents = weightCents;
        }

        int index() { return index; }
        BigInteger remainder() { return remainder; }
    }
}
