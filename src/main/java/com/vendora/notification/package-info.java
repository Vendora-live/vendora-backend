@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "catalog :: domain",
        "mail",
        "order",
        "order :: domain",
        "refund",
        "refund :: domain",
        "shared",
        "shipping",
        "store :: domain"
})
package com.vendora.notification;

import org.springframework.modulith.ApplicationModule;
