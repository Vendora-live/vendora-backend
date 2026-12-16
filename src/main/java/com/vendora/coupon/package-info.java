@ApplicationModule(allowedDependencies = {
        "account :: domain",
        "shared",
        "store",
        "store :: domain"
})
package com.vendora.coupon;

import org.springframework.modulith.ApplicationModule;
