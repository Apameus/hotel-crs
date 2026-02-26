package com.hotel.crs.reservation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(value = HttpStatus.CONFLICT)
public class ReservationConflictException extends RuntimeException {
    private final Reservation reservation;
    public ReservationConflictException(String message, Reservation reservation) {
        super(message);
        this.reservation = reservation;
    }

    public Reservation reservation() {
        return reservation;
    }
}
