package com.hotel.crs.room.search;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class RoomSearchController {

    private static final Logger LOGGER = LoggerFactory.getLogger(RoomSearchController.class);

    private final RoomSearchService roomSearchService;
    private final int defaultPageSize;
    private final int maxPageSize;

    public RoomSearchController(RoomSearchService roomSearchService,
                                @Value("${pagination.default-page-size}") int defaultPageSize,
                                @Value("${pagination.max-page-size}") int maxPageSize) {
        this.roomSearchService = roomSearchService;
        this.maxPageSize = maxPageSize;
        this.defaultPageSize = defaultPageSize;
    }

    @GetMapping("/search")
    public ResponseEntity<List<Room>> searchRooms(@RequestParam @NotNull UUID hotelId,
                                                  @RequestParam @NotNull RoomType roomType,
                                                  @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                                                  @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
                                                  @RequestParam(required = false) @Positive Long minDailyPrice,
                                                  @RequestParam(required = false) @Positive Long maxDailyPrice,
                                                  @RequestParam(defaultValue = "1") @Positive Integer pageNumber,
                                                  @RequestParam(required = false) @Positive Integer pageSize) {
        LOGGER.debug("Received search available rooms request.");
        if (minDailyPrice != null && maxDailyPrice != null && minDailyPrice >= maxDailyPrice) {
            LOGGER.warn("Min price should be greater than max price. Returning BAD_REQUEST.");
            return ResponseEntity.badRequest().build();
        }
        if (checkIn.isAfter(checkOut)){
            LOGGER.warn("checkIn is after checkOut. Returning BAD_REQUEST.");
            return ResponseEntity.badRequest().build();
        }
        pageSize = pageSize == null ? defaultPageSize : Math.max(pageSize, maxPageSize);

        SearchAvailableRoomFilter filter = new SearchAvailableRoomFilter(hotelId, roomType, checkIn, checkOut, minDailyPrice, maxDailyPrice);

        List<Room> availableRooms = roomSearchService.searchAvailableRooms(filter, pageNumber, pageSize);
        return ResponseEntity.ok().body(availableRooms);
    }

}