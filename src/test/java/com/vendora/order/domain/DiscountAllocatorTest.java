package com.vendora.order.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscountAllocatorTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static BigDecimal sum(List<BigDecimal> shares) {
        return shares.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void threeItemsWithRoundingSumExactly() {
        List<BigDecimal> shares = DiscountAllocator.allocate(bd("10.00"), List.of(bd("30.00"), bd("30.00"), bd("30.00")));

        assertEquals(List.of(bd("3.34"), bd("3.33"), bd("3.33")), shares);
        assertEquals(0, bd("10.00").compareTo(sum(shares)));
    }

    @Test
    void singleLineGetsTheWholeDiscount() {
        assertEquals(List.of(bd("5.00")), DiscountAllocator.allocate(bd("5.00"), List.of(bd("40.00"))));
    }

    @Test
    void zeroDiscountGivesZeroShares() {
        List<BigDecimal> shares = DiscountAllocator.allocate(BigDecimal.ZERO, List.of(bd("10.00"), bd("20.00")));

        assertEquals(List.of(bd("0.00"), bd("0.00")), shares);
    }

    @Test
    void unequalLinesShareProportionallyAndLeftoverGoesToTheLargest() {
        // 7.00 over 10 / 20 / 70: 0.70, 1.40, 4.90 -> exact
        assertEquals(List.of(bd("0.70"), bd("1.40"), bd("4.90")),
                DiscountAllocator.allocate(bd("7.00"), List.of(bd("10.00"), bd("20.00"), bd("70.00"))));

        // 1.00 over 10 / 20 / 30: 0.16, 0.33, 0.50 = 0.99 -> leftover 0.01 to the largest (30)
        List<BigDecimal> shares = DiscountAllocator.allocate(bd("1.00"), List.of(bd("10.00"), bd("20.00"), bd("30.00")));
        assertEquals(List.of(bd("0.16"), bd("0.33"), bd("0.51")), shares);
        assertEquals(0, bd("1.00").compareTo(sum(shares)));
    }

    @Test
    void noShareExceedsItsLine() {
        List<BigDecimal> lines = List.of(bd("0.01"), bd("0.01"), bd("0.01"));
        List<BigDecimal> shares = DiscountAllocator.allocate(bd("0.03"), lines);

        for (int i = 0; i < lines.size(); i++) {
            assertTrue(shares.get(i).compareTo(lines.get(i)) <= 0);
        }
        assertEquals(0, bd("0.03").compareTo(sum(shares)));
    }

    @Test
    void leftoverCentsNeverPushAShareAboveItsLine() {
        List<BigDecimal> lines = List.of(bd("0.01"), bd("0.01"), bd("0.01"));

        List<BigDecimal> shares = DiscountAllocator.allocate(bd("0.02"), lines);

        // no line takes both cents; ties go to the lower index
        assertEquals(List.of(bd("0.01"), bd("0.01"), bd("0.00")), shares);
    }

    @Test
    void severalLeftoverCentsGoToTheLargestLinesWithRoomLeft() {
        // 0.08 over 0.01 / 0.01 / 0.10 (sum 0.12): floors 0.00 / 0.00 / 0.06 = 0.06 -> 2 leftover cents
        List<BigDecimal> lines = List.of(bd("0.01"), bd("0.01"), bd("0.10"));

        List<BigDecimal> shares = DiscountAllocator.allocate(bd("0.08"), lines);

        // largest line first (0.06 -> 0.07 -> 0.08), never above 0.10
        assertEquals(List.of(bd("0.00"), bd("0.00"), bd("0.08")), shares);
        assertEquals(0, bd("0.08").compareTo(sum(shares)));
    }

    @Test
    void leftoverSpillsToTheNextLargestWhenTheLargestIsFull() {
        // 0.11 over 0.02 / 0.03 / 0.01 / 0.05 is the whole sum: every line is covered fully
        List<BigDecimal> lines = List.of(bd("0.02"), bd("0.03"), bd("0.01"), bd("0.05"));

        List<BigDecimal> shares = DiscountAllocator.allocate(bd("0.11"), lines);

        assertEquals(lines, shares);
    }

    @Test
    void zeroLineTotalsGiveZeroShares() {
        assertEquals(List.of(bd("0.00")), DiscountAllocator.allocate(bd("5.00"), List.of(BigDecimal.ZERO)));
    }
}
