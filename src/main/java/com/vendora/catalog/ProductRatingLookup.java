package com.vendora.catalog;

import java.util.Collection;
import java.util.Map;

/** Implemented by review: catalog shows ratings but does not know where they come from. */
public interface ProductRatingLookup {

    /** Average star rating and review count per product, one grouped query. Products without reviews are absent. */
    Map<Long, Rating> ratingsOf(Collection<Long> productIds);

    record Rating(double average, long count) {}
}
