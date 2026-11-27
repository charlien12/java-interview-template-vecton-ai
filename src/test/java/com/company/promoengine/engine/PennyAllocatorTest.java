package com.company.promoengine.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PennyAllocatorTest {
    @Test
    void allocatesEqualWeightsWithEarlierLineReceivingRemainderCent() {
        assertEquals(List.of(bd("3.34"), bd("3.33"), bd("3.33")),
                PennyAllocator.allocate(bd("10.00"), List.of(bd("10.00"), bd("10.00"), bd("10.00"))));
    }

    @Test
    void allocatesOneRupeeAcrossThreeEqualWeights() {
        assertEquals(List.of(bd("0.34"), bd("0.33"), bd("0.33")),
                PennyAllocator.allocate(bd("1.00"), List.of(bd("10.00"), bd("10.00"), bd("10.00"))));
    }

    @Test
    void neverAllocatesMoreThanEligibleBase() {
        assertEquals(List.of(bd("0.01"), bd("0.02")),
                PennyAllocator.allocate(bd("1.00"), List.of(bd("0.01"), bd("0.02"))));
    }

    @Test
    void zeroWeightsReceiveNoAllocation() {
        assertEquals(List.of(bd("0.00"), bd("1.00"), bd("0.00")),
                PennyAllocator.allocate(bd("1.00"), List.of(bd("0.00"), bd("5.00"), bd("0.00"))));
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
