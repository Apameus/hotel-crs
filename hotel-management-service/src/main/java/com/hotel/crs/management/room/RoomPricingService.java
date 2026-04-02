package com.hotel.crs.management.room;

import com.hotel.crs.management.common.RoomType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class RoomPricingService { //TODO: WORK IN PROGRESS
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomPricingService.class.getName());
    private final RoomRepository roomRepository;
    private final PriceOverrideRepository priceOverrideRepository;

    public RoomPricingService(RoomRepository roomRepository, PriceOverrideRepository priceOverrideRepository) {
        this.roomRepository = roomRepository;
        this.priceOverrideRepository = priceOverrideRepository;
    }


    public long fetchTotalCostOfReservation(UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut){
        // Sum of the final_daily_price on the RoomInventory for the given dates.
        LOGGER.debug("Fetching total cost for dates: checkIn={}, checkOut={} | of room: type={}, hotelId={} | ", checkIn, checkOut, roomType, hotelId);
        return 0;
    }

    public long fetchFinalDailyPriceOfRoom(UUID hotelId, RoomType roomType, LocalDate date){
        // fetch the final_daily_price on the RoomInventory for the requested date.
        LOGGER.debug("Fetching price for date={} | of room: type={}, hotelId={} |", date, roomType, hotelId);
        return 0;
    }

    private void updateFinalDailyPriceOfRoom(UUID hotelId, RoomType roomType, LocalDate date, long finalPrice){
        LOGGER.debug("Updating final daily price to ({}) at date ({}) for room: type={}, hotelId={}",  finalPrice, date, roomType, hotelId);
    }

    public void createPriceOverride(UUID hotelId, RoomType roomType, long override, LocalDate date){
        LOGGER.debug("Creating price override of value={} at date={} | for room: type={}, hotelId={}", override, date,  roomType, hotelId);
        priceOverrideRepository.createPriceOverride(hotelId, roomType, override, date);
    }

    public void createPriceOverrideForPeriod(UUID hotelId, RoomType roomType, long override, LocalDate fromDate, LocalDate toDate){
        LOGGER.debug("Creating price override of value={} at period: from={}, to={} | for room: type={}, hotelId={}", override, fromDate, toDate,  roomType, hotelId);
        priceOverrideRepository.createPriceOverrideForPeriod(hotelId, roomType, override, fromDate, toDate);
    }

}
