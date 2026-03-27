package com.hotel.crs.management.reservation;

public record CreateReservationResponse(Reservation reservation, String paymentIntentId) {
}
