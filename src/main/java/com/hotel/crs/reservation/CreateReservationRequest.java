package com.hotel.crs.reservation;

import com.hotel.crs.room.RoomType;

import java.time.LocalDate;
import java.util.UUID;

public record CreateReservationRequest(UUID guestId, UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut) { }