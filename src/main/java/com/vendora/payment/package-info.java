@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "catalog :: domain",
        "order",
        "order :: domain",
        "shared",
        "store :: domain"
})
package com.vendora.payment;

import org.springframework.modulith.ApplicationModule;
