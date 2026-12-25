package com.paymentplatform.user;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

public class EmailAlreadyRegisteredException extends ApiException {

    public EmailAlreadyRegisteredException() {
        super(HttpStatus.CONFLICT, "This email is already registered");
    }
}
