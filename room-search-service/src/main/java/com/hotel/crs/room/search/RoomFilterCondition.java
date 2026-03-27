package com.hotel.crs.room.search;

sealed public interface RoomFilterCondition {

    // Optionals
    record OfRoomType(com.hotel.crs.management.room.RoomType roomType) implements RoomFilterCondition {}
    record OfMaxPrice(long price) implements RoomFilterCondition {}
    record OfMinPrice(long price) implements RoomFilterCondition {}
}
