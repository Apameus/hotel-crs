package com.hotel.crs.room;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.UUID;

public record CreateRoomInventoryRequest(@NotNull LocalDate date,
                                         @NotNull UUID hotelId,
                                         @NotNull RoomType roomType,
                                         @NotNull @Positive Integer totalInventory,
                                         @NotNull @Positive Integer availableInventory) {
}
