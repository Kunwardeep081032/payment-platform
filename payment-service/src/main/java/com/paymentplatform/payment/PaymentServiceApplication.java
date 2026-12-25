package com.paymentplatform.payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.paymentplatform.payment", "com.paymentplatform.common"})
public class PaymentServiceApplication {

	/**
	 * Starts payment-service.
	 * Also scans common-lib for the outbox, Kafka error handling and the shared error responses.
	 */
	public static void main(String[] args) {
		SpringApplication.run(PaymentServiceApplication.class, args);
	}

}
