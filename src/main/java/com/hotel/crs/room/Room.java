package com.hotel.crs.room;

import java.util.UUID;

public record Room(UUID hotelId, RoomType type, long basePrice, int capacity) {
}
