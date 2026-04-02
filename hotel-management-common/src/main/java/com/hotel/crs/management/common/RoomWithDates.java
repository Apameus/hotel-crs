package com.hotel.crs.management.common;

import java.time.LocalDate;
import java.util.UUID;

public record RoomWithDates(UUID hotelId, RoomType roomType, LocalDate begin, LocalDate end) {
}
