package com.paymentplatform.workers;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NotificationWorkersApplication {

	/**
	 * Starts the notification workers: one Kafka consumer per channel, no web server and no database.
	 * Delivered ids are kept in Redis instead, so a redelivered request is not sent twice.
	 */
	public static void main(String[] args) {
		SpringApplication.run(NotificationWorkersApplication.class, args);
	}

}
