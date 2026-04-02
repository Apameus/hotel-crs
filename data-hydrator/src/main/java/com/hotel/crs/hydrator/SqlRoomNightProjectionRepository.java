package com.hotel.crs.hydrator;

import com.hotel.crs.management.common.RoomWithDates;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;
import java.util.function.Consumer;

import static com.hotel.crs.sql.tables.AvailableRoomNight.AVAILABLE_ROOM_NIGHT;
import static com.hotel.crs.sql.tables.ProcessedEvent.PROCESSED_EVENT;

@Repository
public class SqlRoomNightProjectionRepository implements RoomNightProjectionRepository {
    private final DSLContext dsl;

    public SqlRoomNightProjectionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void decrementAvailabilityOfRoom(EventProjection eventProjection, RoomWithDates roomDates) {
        withinProjectionTransaction(eventProjection, context -> {
            context.update(AVAILABLE_ROOM_NIGHT)
                    .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT.subtract(1))
                    .where(matchesRoomWithDates(roomDates))
                    .execute();
        });
    }

    @Override
    public void incrementAvailabilityOfRoom(EventProjection eventProjection, RoomWithDates roomDates) {
        withinProjectionTransaction(eventProjection, context -> {
            context.update(AVAILABLE_ROOM_NIGHT)
                    .set(AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT, AVAILABLE_ROOM_NIGHT.AVAILABLE_COUNT.add(1))
                    .where(matchesRoomWithDates(roomDates))
                    .execute();
        });
    }

    @Override
    public void updatePriceOfRoom(EventProjection eventProjection, RoomWithDates roomDates, long updatedPrice) {
        withinProjectionTransaction(eventProjection, context -> {
            context.update(AVAILABLE_ROOM_NIGHT)
                    .set(AVAILABLE_ROOM_NIGHT.PRICE, updatedPrice)
                    .where(matchesRoomWithDates(roomDates))
                    .or(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.eq(roomDates.end())) // NOTE: End date is included
                    .execute();
        });

    }


    //    ***************** HELPERS *********************

    private void withinProjectionTransaction(EventProjection eventProjection, Consumer<DSLContext> action) {
        dsl.transaction(conf -> {
            DSLContext context = DSL.using(conf);

            context.insertInto(PROCESSED_EVENT)
                    .set(PROCESSED_EVENT.PROJECTION_KEY, eventProjection.projectionKey())
                    .set(PROCESSED_EVENT.EVENT_ID, eventProjection.eventId())
                    .set(PROCESSED_EVENT.EVENT_TYPE, eventProjection.eventType().name())
                    .set(PROCESSED_EVENT.PROCESSED_AT, eventProjection.processedAt())
                    .execute();

            action.accept(context);
        });
    }

    private Condition matchesRoomWithDates(RoomWithDates roomDates) {
        return AVAILABLE_ROOM_NIGHT.HOTEL_ID.eq(roomDates.hotelId())
                .and(AVAILABLE_ROOM_NIGHT.ROOM_TYPE.eq(roomDates.roomType().name()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.greaterOrEqual(roomDates.begin()))
                .and(AVAILABLE_ROOM_NIGHT.AVAILABLE_DATE.lessThan(roomDates.end()));
    }

}
