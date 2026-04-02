package com.hotel.crs.room.search;

import com.hotel.crs.management.common.RoomType;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public record SearchAvailableRoomFilter(UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut, Long minDailyPrice, Long maxDailyPrice) {

    public Optional<RoomType> roomTypeAsOptional() {
        return Optional.ofNullable(roomType);
    }

    public Optional<Long> minPriceAsOptional() {
        return Optional.ofNullable(minDailyPrice);
    }

    public Optional<Long> maxPriceAsOptional() {
        return Optional.ofNullable(maxDailyPrice);
    }
}
