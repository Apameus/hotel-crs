package com.hotel.crs.management.room;

import java.util.UUID;

public record Room(UUID hotelId, RoomType type, long price) {
}
