package com.paymentplatform.user;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

public class UserNotFoundException extends ApiException {

    public UserNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "User " + id + " not found");
    }
}
