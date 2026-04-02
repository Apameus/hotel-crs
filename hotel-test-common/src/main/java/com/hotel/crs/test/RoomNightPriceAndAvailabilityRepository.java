package com.hotel.crs.test;

import com.hotel.crs.management.common.RoomType;
import com.hotel.crs.management.common.RoomWithDates;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface RoomNightPriceAndAvailabilityRepository {
    Optional<Integer> getRoomAvailabilityCount(UUID hotelId, RoomType roomType, LocalDate night);
    Map<LocalDate, Integer> getRoomAvailabilityCountInDateRange(RoomWithDates roomWithDates);

    Optional<Long> getRoomNightlyPrice(UUID hotelId, RoomType roomType, LocalDate night);
    Map<LocalDate, Long> getRoomNightlyPriceInDateRange(RoomWithDates roomWithDates);
}
