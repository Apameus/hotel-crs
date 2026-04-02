package com.hotel.crs.room.search;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomWithDates;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AvailableRoomRepository {
    List<Room> getAvailableRoomsWithConditions(UUID hotelId, LocalDate checkIn, LocalDate checkOut, Collection<RoomFilterCondition> conditions, int pageNumber, int pageSize);

    void decrementRoomAvailabilityCount(RoomWithDates roomWithDates);
    void incrementRoomAvailabilityCount(RoomWithDates roomWithDates);

    void updateRoomPrice(RoomWithDates roomWithDates, long newPrice);
    void addNewAvailableRoom(RoomWithDates roomWithDates, long nightlyPrice, int availabilityCount);


}
