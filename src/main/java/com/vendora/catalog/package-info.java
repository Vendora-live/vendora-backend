@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.catalog;

import org.springframework.modulith.ApplicationModule;
