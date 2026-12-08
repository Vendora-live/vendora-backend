package com.vendora.ecommerce_backend;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Full-context integration test — requires running infrastructure (Redis, DB).
 * Run separately via: mvn test -Dgroups=integration
 */
@Disabled("Full context load requires Redis + PostgreSQL. Run as part of integration-test phase.")
class EcommerceBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
