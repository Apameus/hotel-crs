package com.hotel.crs.management.reservation;

import com.hotel.crs.management.NotFoundException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository {

    Optional<Reservation> getReservationById(UUID reservationId);
    Optional<Reservation> getReservationByIdempotencyKey(String idempotencyKey);

    void createReservation(Reservation reservation, String idempotencyKey) throws ReservationConflictException;
    void cancelReservation(Reservation reservation) throws NotFoundException;

    void updateReservationStatus(UUID reservationId, ReservationStatus newStatus, ReservationStatus expectedStatus) throws NotFoundException, ReservationStatusException;

    void claimIdempotencyKey(String idempotencyKey, UUID reservationId, Instant expiration) throws IdempotentOperationException;
    Optional<IdempotencyStatus> getIdempotencyStatus(String idempotencyKey);
}
