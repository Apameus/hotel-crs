package com.hotel.crs.management.reservation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(value = HttpStatus.CONFLICT)
public final class NotAllowedToCancelReservation extends Exception {
    private final ReservationStatus status;
    public NotAllowedToCancelReservation(String message, ReservationStatus status) {
        super(message);
        this.status = status;
    }

    public NotAllowedToCancelReservation(ReservationStatus status) {
        this.status = status;
    }

    public ReservationStatus status() {
        return status;
    }
}
