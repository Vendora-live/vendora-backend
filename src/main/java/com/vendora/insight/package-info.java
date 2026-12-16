@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "account :: dto",
        "cart",
        "catalog",
        "order",
        "order :: domain",
        "payment",
        "refund",
        "refund :: domain",
        "review",
        "shared",
        "shipping",
        "store",
        "store :: domain"
})
package com.vendora.insight;

import org.springframework.modulith.ApplicationModule;
