package com.hotel.crs.room.search;

import com.hotel.crs.management.common.RoomType;

sealed public interface RoomFilterCondition {

    // Optionals
    record OfRoomType(RoomType roomType) implements RoomFilterCondition {}
    record OfMaxPrice(long price) implements RoomFilterCondition {}
    record OfMinPrice(long price) implements RoomFilterCondition {}
}
