package com.hotel.crs.reservation;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.UUID;

public record Reservation(UUID reservation_id, UUID guest_id, UUID hotel_id, LocalDate check_in, LocalDate check_out,
                          ReservationStatus status, long totalPrice, String payment_intent_id, Timestamp expiresAt, String idempotencyKey) {
}
