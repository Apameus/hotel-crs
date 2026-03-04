package com.hotel.crs.reservation;

import java.util.UUID;

public record CreateReservationResponse(Reservation reservation, String paymentIntentId) {
}
