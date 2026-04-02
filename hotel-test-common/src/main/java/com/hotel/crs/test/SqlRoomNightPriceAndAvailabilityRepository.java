package com.hotel.crs.test;

import com.hotel.crs.management.common.RoomType;
import com.hotel.crs.management.common.RoomWithDates;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.hotel.crs.sql.tables.AvailableRoomNight.AVAILABLE_ROOM_NIGHT;

@Repository
public class SqlRoomNightPriceAndAvailabilityRepository implements RoomNightPriceAndAvailabilityRepository {
    private final DSLContext dsl;

    public SqlRoomNightPriceAndAvailabilityRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Integer> getRoomAvailabilityCount(UUID hotelId, RoomType roomType, LocalDate night) {
        return dsl.select(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT)
                .from(AVAILABLE_ROOM_NIGHT)
                .where(matchesRoomNight(hotelId, roomType, night))
                .fetchOptional(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT);
    }

    @Override
    public Map<LocalDate, Integer> getRoomAvailabilityCountInDateRange(RoomWithDates roomWithDates) {
        return dsl.select(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE)
                .from(AVAILABLE_ROOM_NIGHT)
                .where(matchesRoomWithDates(roomWithDates))
                .fetchMap(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE, AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT);
    }

    @Override
    public Optional<Long> getRoomNightlyPrice(UUID hotelId, RoomType roomType, LocalDate night) {
        return dsl.select(AVAILABLE_ROOM_NIGHT.PRICE)
                .from(AVAILABLE_ROOM_NIGHT)
                .where(matchesRoomNight(hotelId, roomType, night))
                .fetchOptional(AVAILABLE_ROOM_NIGHT.PRICE);
    }

    @Override
    public Map<LocalDate, Long> getRoomNightlyPriceInDateRange(RoomWithDates roomWithDates) {
        return dsl.select(AVAILABLE_ROOM_NIGHT.PRICE, AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE)
                .from(AVAILABLE_ROOM_NIGHT)
                .where(matchesRoomWithDates(roomWithDates))
                .fetchMap(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE, AVAILABLE_ROOM_NIGHT.PRICE);
    }


    //    ***************** HELPERS *********************

    private Condition matchesRoomWithDates(RoomWithDates roomWithDates) {
        return AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(roomWithDates.hotelId())
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomWithDates.roomType().name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.greaterOrEqual(roomWithDates.begin()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.lessThan(roomWithDates.end()));
    }

    private Condition matchesRoomNight(UUID hotelId, RoomType roomType, LocalDate night) {
        return AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(hotelId)
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomType.name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.eq(night));
    }
}
