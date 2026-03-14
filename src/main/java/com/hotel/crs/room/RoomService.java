package com.hotel.crs.room;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class RoomService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomService.class.getName());
    private final RoomRepository roomRepository;
    private final AvailableRoomRepository availableRoomRepository;
    private final RoomPricingService roomPricingService;

    public RoomService(RoomRepository roomRepository, AvailableRoomRepository availableRoomRepository, RoomPricingService roomPricingService) {
        this.roomRepository = roomRepository;
        this.availableRoomRepository = availableRoomRepository;
        this.roomPricingService = roomPricingService;
    }

    public List<Room> searchAvailableRooms(SearchAvailableRoomFilter filter, int pageNumber, int pageSize) {
        LOGGER.debug("Searching available rooms for filter {}", filter);
        List<RoomFilterCondition> conditions = generateFilterConditions(filter);
        return availableRoomRepository.getAvailableRoomsWithConditions(filter.hotelId(), filter.checkIn(), filter.checkOut(), conditions, pageNumber, pageSize);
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

    public Optional<Integer> getRoomAvailabilityAtDate(UUID hotelId, RoomType roomType, LocalDate date){
        return roomRepository.getRoomAvailableInventory(hotelId, roomType, date);
    }

    public void deleteRoom(UUID hotelId, RoomType roomType) {
        LOGGER.debug("Deleting room {} of hotelID {}", roomType.name(), hotelId);

        //todo
//        roomRepository.deleteRoom(hotelId, roomType);
//        roomRepository.deleteRoomInventory(UUID hotelId, RoomType roomType, LocalDate deletionStartingDate);
    }



// ********************************************** HELPERS ***************************************************************************

    private List<RoomFilterCondition> generateFilterConditions(SearchAvailableRoomFilter filter) {
        List<RoomFilterCondition> conditions = new ArrayList<>();

        Optional<RoomType> roomType = filter.roomTypeAsOptional();
        Optional<Long> minPrice = filter.minPriceAsOptional();
        Optional<Long> maxPrice = filter.maxPriceAsOptional();

        roomType.ifPresent(type -> conditions.add(new RoomFilterCondition.OfRoomType(type)));
        minPrice.ifPresent(min -> conditions.add(new RoomFilterCondition.OfMinPrice(min)));
        maxPrice.ifPresent(max -> conditions.add(new RoomFilterCondition.OfMaxPrice(max)));

        return conditions;
    }
}
