@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "catalog",
        "catalog :: domain",
        "coupon",
        "coupon :: domain",
        "coupon :: dto",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.cart;

import org.springframework.modulith.ApplicationModule;
