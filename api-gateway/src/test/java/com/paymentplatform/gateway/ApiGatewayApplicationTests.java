package com.paymentplatform.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ApiGatewayApplicationTests {

	/**
	 * Starts the gateway with its real configuration, without connecting to Redis or user-service.
	 * Fails if any bean cannot be created, such as invalid rate limit settings.
	 */
	@Test
	void contextLoads() {
	}

}
