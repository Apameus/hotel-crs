package com.hotel.crs.management.room;

import com.hotel.crs.management.common.RoomType;

import java.time.LocalDate;
import java.util.UUID;

public interface PriceOverrideRepository {

    void createPriceOverride(UUID hotelId, RoomType roomType, long override, LocalDate date);
    void createPriceOverrideForPeriod(UUID hotelId, RoomType roomType, long override, LocalDate fromDate, LocalDate toDate);
}
