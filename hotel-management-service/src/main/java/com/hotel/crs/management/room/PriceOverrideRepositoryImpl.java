package com.hotel.crs.management.room;

import com.hotel.crs.management.common.RoomType;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.UUID;

@Repository
public class PriceOverrideRepositoryImpl implements PriceOverrideRepository {

    @Override
    public void createPriceOverride(UUID hotelId, RoomType roomType, long override, LocalDate date) {

    }

    @Override
    public void createPriceOverrideForPeriod(UUID hotelId, RoomType roomType, long override, LocalDate fromDate, LocalDate toDate) {

    }
}
