@ApplicationModule(allowedDependencies = {
        "account",
        "account :: domain",
        "shared"
})
package com.vendora.store;

import org.springframework.modulith.ApplicationModule;
