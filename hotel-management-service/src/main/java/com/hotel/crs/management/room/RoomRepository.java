package com.hotel.crs.management.room;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface RoomRepository {
    void createRoom(Room room);
    void createRoomInventory(UUID hotelId, RoomType roomType, LocalDate date, long finalDailyPrice, int totalInventory, int availableInventory);
    Optional<Integer> getRoomAvailableInventory(UUID hotelId, RoomType roomType, LocalDate date);
}
