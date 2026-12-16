@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "cart",
        "cart :: domain",
        "catalog",
        "catalog :: domain",
        "coupon",
        "notification",
        "notification :: dto",
        "payment",
        "payment :: domain",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.order;

import org.springframework.modulith.ApplicationModule;
