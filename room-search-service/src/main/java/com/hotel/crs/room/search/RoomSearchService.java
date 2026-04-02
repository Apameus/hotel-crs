package com.hotel.crs.room.search;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class RoomSearchService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RoomSearchService.class);

    private final AvailableRoomRepository availableRoomRepository;

    public RoomSearchService(AvailableRoomRepository availableRoomRepository) {
        this.availableRoomRepository = availableRoomRepository;
    }

    public List<Room> searchAvailableRooms(SearchAvailableRoomFilter filter, int pageNumber, int pageSize) {
        LOGGER.debug("Searching available rooms for filter {}", filter);
        List<RoomFilterCondition> conditions = generateFilterConditions(filter);
        return availableRoomRepository.getAvailableRoomsWithConditions(filter.hotelId(), filter.checkIn(), filter.checkOut(), conditions, pageNumber, pageSize);
    }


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