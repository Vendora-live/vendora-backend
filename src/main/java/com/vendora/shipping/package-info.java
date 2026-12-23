@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "order",
        "order :: domain",
        "shared",
        "store :: domain"
})
package com.vendora.shipping;

import org.springframework.modulith.ApplicationModule;
