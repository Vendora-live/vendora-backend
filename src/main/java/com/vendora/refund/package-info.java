@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "catalog",
        "catalog :: domain",
        "notification",
        "notification :: dto",
        "order",
        "order :: domain",
        "payment",
        "payment :: domain",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.refund;

import org.springframework.modulith.ApplicationModule;
