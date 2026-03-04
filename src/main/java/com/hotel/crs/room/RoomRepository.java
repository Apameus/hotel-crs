package com.hotel.crs.room;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface RoomRepository {
    void createRoom(Room room);
    void createRoomInventory(Room room, LocalDate date, int totalInventory, int availableInventory);
    Optional<Integer> getRoomAvailableInventory(UUID hotelId, RoomType roomType, LocalDate date);
}
