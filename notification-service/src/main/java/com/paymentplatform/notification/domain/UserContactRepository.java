package com.paymentplatform.notification.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Repository pattern: the rest of the service reads and writes contacts only through this interface. */
public interface UserContactRepository extends JpaRepository<UserContact, UUID> {
}
