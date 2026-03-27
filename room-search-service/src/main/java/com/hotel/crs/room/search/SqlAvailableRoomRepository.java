package com.hotel.crs.room.search;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.hotel.crs.management.room.Room;
import com.hotel.crs.management.room.RoomType;
import com.hotel.crs.sql.tables.records.AvailableRoomNightRecord;
import org.jooq.*;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import static com.hotel.crs.sql.tables.AvailableRoomNight.AVAILABLE_ROOM_NIGHT;


@Repository
public class SqlAvailableRoomRepository implements AvailableRoomRepository {
    private final DSLContext dsl;

    public SqlAvailableRoomRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<Room> getAvailableRoomsWithConditions(UUID hotelId, LocalDate checkIn, LocalDate checkOut, Collection<RoomFilterCondition> conditions, int pageNumber, int pageSize) {
        int availableNights = (int) checkIn.datesUntil(checkOut).count();
        int offset = (pageNumber - 1) * pageSize;

        Condition whereConditions =
                AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(hotelId)
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.greaterOrEqual(checkIn))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.lessThan(checkOut))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT.greaterThan(0));

        Condition havingConditions = DSL.count(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE).eq(availableNights);
        Field<Long> totalPrice = DSL.sum(AVAILABLE_ROOM_NIGHT.PRICE).cast(Long.class).as("total_price");

        for (RoomFilterCondition condition : conditions) {
            switch (condition) {
                case RoomFilterCondition.OfMinPrice(long minPrice) -> havingConditions = havingConditions.and(totalPrice.greaterOrEqual(minPrice));
                case RoomFilterCondition.OfMaxPrice(long maxPrice) -> havingConditions = havingConditions.and(totalPrice.lessOrEqual(maxPrice));
                case RoomFilterCondition.OfRoomType(RoomType type) -> whereConditions = whereConditions.and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(type.name()));
            }
        }

        return dsl.select(
                AVAILABLE_ROOM_NIGHT.HOTEL_ID,
                AVAILABLE_ROOM_NIGHT.ROOM_TYPE,
                totalPrice
        )
                .from(AVAILABLE_ROOM_NIGHT)
                .where(whereConditions)
                .groupBy(
                        AVAILABLE_ROOM_NIGHT.HOTEL_ID,
                        AVAILABLE_ROOM_NIGHT.ROOM_TYPE
                )
                .having(havingConditions)
                .orderBy(totalPrice.asc(), AVAILABLE_ROOM_NIGHT.ROOM_TYPE.asc())
                .offset(offset)
                .limit(pageSize)
                .fetch(r -> new Room(
                        r.get(AVAILABLE_ROOM_NIGHT.HOTEL_ID),
                        RoomType.valueOf(r.get(AVAILABLE_ROOM_NIGHT.ROOM_TYPE)),
                        r.get(totalPrice))
                );
    }

    /**
     * Decrements the availability count of the specified room for the given dates. Note that the end date is inclusive.
     */
    @Override
    public void decrementRoomAvailableCount(RoomWithDates roomWithDates) {
        dsl.update(AVAILABLE_ROOM_NIGHT)
                .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT.subtract(1))
                .where(AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(roomWithDates.hotelId()))
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomWithDates.roomType().name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.between(roomWithDates.begin(), roomWithDates.end()))
                .execute();
    }

    /**
     * Increments the availability count of the specified room for the given dates. Note that the end date is inclusive.
     */
    @Override
    public void incrementRoomAvailableCount(RoomWithDates roomWithDates) {
        dsl.update(AVAILABLE_ROOM_NIGHT)
                .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT.add(1))
                .where(AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(roomWithDates.hotelId()))
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomWithDates.roomType().name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.between(roomWithDates.begin(), roomWithDates.end()))
                .execute();
    }

    /**
     * Updates the room price for the specified period. Note that the end date is included.
     */
    @Override
    public void updateRoomPrice(RoomWithDates roomWithDates, long updatedNightlyPrice) {
        dsl.update(AVAILABLE_ROOM_NIGHT)
                .set(AVAILABLE_ROOM_NIGHT.PRICE, updatedNightlyPrice)
                .where(AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(roomWithDates.hotelId()))
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomWithDates.roomType().name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.between(roomWithDates.begin(), roomWithDates.end()))
                .execute();
    }

    @Override
    public void addNewAvailableRoom(RoomWithDates roomWithDates, long nightlyPrice, int availabilityCount) {
        List<LocalDate> dates = roomWithDates.begin().datesUntil(roomWithDates.end().plusDays(1)).toList(); // plusDays(1) to make it inclusive

        List<InsertSetMoreStep<AvailableRoomNightRecord>> inserts = dates.stream()
                .map(date -> dsl.insertInto(AVAILABLE_ROOM_NIGHT)
                        .set(AVAILABLE_ROOM_NIGHT.HOTEL_ID, roomWithDates.hotelId())
                        .set(AVAILABLE_ROOM_NIGHT.ROOM_TYPE, roomWithDates.roomType().name())
                        .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE, date)
                        .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, availabilityCount)
                        .set(AVAILABLE_ROOM_NIGHT.PRICE, nightlyPrice))
                .toList();

        if (!inserts.isEmpty()) {
            dsl.batch(inserts).execute();
        }

        //todo: consider adding "onDuplicateKeyUpdate" logic
    }


}
