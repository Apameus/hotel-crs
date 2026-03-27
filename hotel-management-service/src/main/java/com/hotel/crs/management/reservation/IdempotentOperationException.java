package com.hotel.crs.management.reservation;


import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(value = HttpStatus.CONFLICT)
public final class IdempotentOperationException extends Exception {
    public IdempotentOperationException(String message) {
        super(message);
    }
}
