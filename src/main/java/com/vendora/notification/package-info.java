@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "catalog",
        "catalog :: domain",
        "mail",
        "order",
        "order :: domain",
        "payment",
        "refund",
        "refund :: domain",
        "shared",
        "shipping",
        "store :: domain"
})
package com.vendora.notification;

import org.springframework.modulith.ApplicationModule;
