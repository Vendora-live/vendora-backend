@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "notification",
        "order",
        "order :: domain",
        "shared",
        "store :: domain"
})
package com.vendora.shipping;

import org.springframework.modulith.ApplicationModule;
