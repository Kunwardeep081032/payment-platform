package com.paymentplatform.workers;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class NotificationWorkersApplicationTests {

	/**
	 * Starts the workers with their real configuration, without connecting to Kafka, Redis or the mail server.
	 * Fails if any bean cannot be created, such as a sender stack or invalid retry settings.
	 */
	@Test
	void contextLoads() {
	}

}
