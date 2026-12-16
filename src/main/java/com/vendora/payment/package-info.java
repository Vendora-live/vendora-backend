@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "catalog :: domain",
        "coupon",
        "notification",
        "order",
        "order :: domain",
        "shared",
        "store :: domain"
})
package com.vendora.payment;

import org.springframework.modulith.ApplicationModule;
