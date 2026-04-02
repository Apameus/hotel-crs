package com.hotel.crs.management.reservation;

import com.hotel.crs.management.common.RoomType;

import java.time.LocalDate;
import java.util.UUID;

public record CreateReservationRequest(UUID guestId, UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut) { }