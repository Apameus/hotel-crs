package com.hotel.crs.management.reservation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public final class ReservationStatusException extends Exception {
    public ReservationStatusException(String message) {
        super(message);
    }
}
