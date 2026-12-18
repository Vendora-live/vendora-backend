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
     * Share per line = discount x lineTotal / sum (2 dp, rounded down). The leftover cents are handed
     * out one at a time to the line with the largest total that still has room (the lower index on a
     * tie). Shares sum to {@code min(discount, sum)} and never exceed their line total.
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
        BigDecimal cent = new BigDecimal("0.01");
        int leftoverCents = capped.subtract(allocated).movePointRight(2).intValueExact();
        for (int n = 0; n < leftoverCents; n++) {
            int pick = -1;
            for (int i = 0; i < lineTotals.size(); i++) {
                if (shares.get(i).compareTo(lineTotals.get(i)) >= 0) continue; // line is full
                if (pick < 0 || lineTotals.get(i).compareTo(lineTotals.get(pick)) > 0) pick = i;
            }
            shares.set(pick, shares.get(pick).add(cent));
        }
        return shares;
    }
}
