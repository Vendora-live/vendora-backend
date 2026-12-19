@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "notification",
        "order",
        "order :: domain",
        "order :: dto",
        "payment",
        "payment :: domain",
        "shared"
})
package com.vendora.checkout;

import org.springframework.modulith.ApplicationModule;
