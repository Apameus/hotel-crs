package com.hotel.crs.management.room;

import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/rooms")
public final class RoomController {
    private static final Logger LOGGER = LoggerFactory.getLogger(RoomController.class.getName());
    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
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
