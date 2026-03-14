package com.hotel.crs.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/rooms")
public final class RoomController {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomController.class.getName());
    private final RoomService roomService;
    private final int defaultPageSize;
    private final int maxPageSize;

    public RoomController(RoomService roomService, @Value("${pagination.default-page-size}") int defaultPageSize, @Value("${pagination.max-page-size}") int maxPageSize) {
        this.roomService = roomService;
        this.defaultPageSize = defaultPageSize;
        this.maxPageSize = maxPageSize;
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

        List<Room> availableRooms = roomService.searchAvailableRooms(filter, pageNumber, pageSize);
        return ResponseEntity.ok().body(availableRooms);
    }


    //    @PreAuthorize("")
    @PostMapping
    public ResponseEntity<?> createRoom(@RequestBody @Valid CreateRoomRequest createRoomRequest) {
        LOGGER.info("Creating room with hotel-id ({}), room-type ({}), base-price ({})", createRoomRequest.hotelId(), createRoomRequest.type(), createRoomRequest.basePrice());
        Room room = new Room(createRoomRequest.hotelId(), createRoomRequest.type(), createRoomRequest.basePrice());
        roomService.createRoom(room);
        return ResponseEntity.ok().build();
    }

    //    @PreAuthorize("")
    @PostMapping("/create-inventory")
    public ResponseEntity<?> createRoomInventory(@RequestBody @Valid CreateRoomInventoryRequest createInventoryRequest) {
        if (createInventoryRequest.date().isBefore(LocalDate.now())) {
            LOGGER.warn("Rejection creation of room inventory. Invalid date() {}", createInventoryRequest.date());
            return ResponseEntity.badRequest().build();
        }
        roomService.createRoomInventory(createInventoryRequest.hotelId(), createInventoryRequest.roomType(),
                createInventoryRequest.date(), createInventoryRequest.totalInventory(), createInventoryRequest.availableInventory());
        return ResponseEntity.ok().build();
    }

    //    @PreAuthorize("")
    @DeleteMapping("/{hotelId}")
    public ResponseEntity<?> deleteRoom(@RequestParam @NotNull UUID hotelId, @RequestBody @NotNull RoomType roomType) {
        LOGGER.info("Deleting room {} of hotel {}", roomType, hotelId);
        roomService.deleteRoom(hotelId, roomType);
        return ResponseEntity.ok().build();
    }


}
