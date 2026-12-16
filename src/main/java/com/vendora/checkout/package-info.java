@ApplicationModule(allowedDependencies = {
        "order",
        "order :: domain",
        "payment",
        "payment :: domain"
})
package com.vendora.checkout;

import org.springframework.modulith.ApplicationModule;
