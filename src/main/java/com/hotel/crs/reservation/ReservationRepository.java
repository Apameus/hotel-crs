package com.hotel.crs.reservation;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository {
    Optional<Reservation> getReservationById(UUID reservationId);

    Optional<Reservation> findReservationWithIdempotencyKey(String idempotencyKey);

    void createReservation(UUID reservationID, UUID guestId, UUID hotelId, LocalDate checkIn,
                           LocalDate checkOut, ReservationStatus reservationStatus, String paymentIntentId,
                           int paymentExpiryWindowInMinutes, String idempotencyKey) throws ReservationConflictException;

    void cancelReservation(UUID reservationId);
}
