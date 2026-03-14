package com.hotel.crs.room;

sealed public interface RoomFilterCondition {

    // Required
//    record OfHotelId(UUID hotelId) implements RoomFilterCondition {}
//    record OfCheckInDate(LocalDate checkIn) implements RoomFilterCondition {}
//    record OfCheckOutDate(LocalDate checkOut) implements RoomFilterCondition {}


    // Optionals
    record OfRoomType(RoomType roomType) implements RoomFilterCondition {}
    record OfMaxPrice(long price) implements RoomFilterCondition {}
    record OfMinPrice(long price) implements RoomFilterCondition {}
}
