package com.hotel.crs.management.room;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class RoomService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomService.class.getName());
    private final RoomRepository roomRepository;
    private final RoomPricingService roomPricingService;

    public RoomService(RoomRepository roomRepository, RoomPricingService roomPricingService) {
        this.roomRepository = roomRepository;
        this.roomPricingService = roomPricingService;
    }

    public void createRoom(Room room) {
        LOGGER.debug("Creating room {}", room);
        roomRepository.createRoom(room);
    }

    public void createRoomInventory(UUID hotelId, RoomType roomType, LocalDate date, int totalInventory, int availableInventory){
        LOGGER.debug("Creating inventory for room {} of hotelID {} at day {} with total inventory {} and available inventory {}", roomType.name(), hotelId, date, totalInventory, availableInventory);

        long finalDailyPrice = roomPricingService.fetchFinalDailyPriceOfRoom(hotelId, roomType, date);
        roomRepository.createRoomInventory(hotelId, roomType, date, finalDailyPrice, totalInventory, availableInventory);
    }

    public void deleteRoom(UUID hotelId, RoomType roomType) {
        LOGGER.debug("Deleting room {} of hotelID {}", roomType.name(), hotelId);

        //todo
//        roomRepository.deleteRoom(hotelId, roomType);
//        roomRepository.deleteRoomInventory(UUID hotelId, RoomType roomType, LocalDate deletionStartingDate);
    }



// ********************************************** HELPERS ***************************************************************************

}
