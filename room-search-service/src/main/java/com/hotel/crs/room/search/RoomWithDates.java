package com.hotel.crs.room.search;

import com.hotel.crs.management.room.RoomType;

import java.time.LocalDate;
import java.util.UUID;

public record RoomWithDates(UUID hotelId, RoomType roomType, LocalDate begin, LocalDate end) {
}
