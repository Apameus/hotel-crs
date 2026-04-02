package com.hotel.crs.management.common;

import java.util.UUID;

public record Room(UUID hotelId, RoomType type, long price) {
}
