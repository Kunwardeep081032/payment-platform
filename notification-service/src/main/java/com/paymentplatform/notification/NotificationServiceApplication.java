package com.paymentplatform.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication(scanBasePackages = {"com.paymentplatform.notification", "com.paymentplatform.common"})
public class NotificationServiceApplication {

	/**
	 * Starts notification-service.
	 * Also scans common-lib for the outbox, Kafka error handling and the shared error responses.
	 */
	public static void main(String[] args) {
		SpringApplication.run(NotificationServiceApplication.class, args);
	}

}
