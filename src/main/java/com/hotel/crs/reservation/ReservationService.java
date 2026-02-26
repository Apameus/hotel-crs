package com.hotel.crs.reservation;

import java.util.Optional;
import java.util.UUID;

public interface ReservationService {

    Optional<String> createReservation(CreateReservationDTO createReservationDTO);
    void cancelReservation(UUID reservationId);
    Optional<Reservation> getReservation(UUID reservationId);
}
