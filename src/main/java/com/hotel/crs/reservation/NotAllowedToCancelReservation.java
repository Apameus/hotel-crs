package com.hotel.crs.reservation;

public final class NotAllowedToCancelReservation extends RuntimeException {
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
