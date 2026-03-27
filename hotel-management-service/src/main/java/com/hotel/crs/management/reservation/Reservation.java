package com.hotel.crs.management.reservation;

import com.hotel.crs.management.room.RoomType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Reservation(UUID reservationId, UUID guestId, UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut,
                          ReservationStatus status, long totalPrice, String paymentIntentId, Instant paymentExpiration) {
}
