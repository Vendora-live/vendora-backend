package com.vendora.order.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Spreads a coupon discount over order lines so the shares add up to exactly the discount. */
public final class DiscountAllocator {

    private DiscountAllocator() {
    }

    /**
     * Share per line = discount x lineTotal / sum (2 dp, rounded down). The leftover cents go to the
     * line with the largest total (the first one on a tie). Shares sum to {@code discount} and never
     * exceed their line total.
     */
    public static List<BigDecimal> allocate(BigDecimal discount, List<BigDecimal> lineTotals) {
        BigDecimal sum = lineTotals.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> shares = new ArrayList<>();
        if (sum.signum() <= 0) {
            lineTotals.forEach(l -> shares.add(BigDecimal.ZERO.setScale(2)));
            return shares;
        }
        BigDecimal capped = discount.min(sum);
        BigDecimal allocated = BigDecimal.ZERO;
        for (BigDecimal line : lineTotals) {
            BigDecimal share = capped.multiply(line).divide(sum, 2, RoundingMode.DOWN);
            shares.add(share);
            allocated = allocated.add(share);
        }
        int largest = 0;
        for (int i = 1; i < lineTotals.size(); i++) {
            if (lineTotals.get(i).compareTo(lineTotals.get(largest)) > 0) largest = i;
        }
        shares.set(largest, shares.get(largest).add(capped.subtract(allocated)));
        return shares;
    }
}
