@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "cart",
        "cart :: domain",
        "catalog",
        "catalog :: domain",
        "coupon",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.order;

import org.springframework.modulith.ApplicationModule;
