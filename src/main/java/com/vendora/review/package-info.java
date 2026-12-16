@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "catalog",
        "catalog :: domain",
        "order",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.review;

import org.springframework.modulith.ApplicationModule;
