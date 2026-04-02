package com.hotel.crs.hydrator;

import com.hotel.crs.management.common.RoomWithDates;

public interface RoomNightProjectionRepository {

    void decrementAvailabilityOfRoom(EventProjection eventProjection, RoomWithDates roomDates);
    void incrementAvailabilityOfRoom(EventProjection eventProjection, RoomWithDates roomDates);

    /**
     * Updates the price of room in the given dates (end date included)
     **/
    void updatePriceOfRoom(EventProjection eventProjection, RoomWithDates roomDates, long updatedPrice);

}
