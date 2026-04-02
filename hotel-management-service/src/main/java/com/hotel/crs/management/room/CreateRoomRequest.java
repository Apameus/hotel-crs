package com.hotel.crs.management.room;

import com.hotel.crs.management.common.RoomType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record CreateRoomRequest(@NotNull UUID hotelId,
                                @NotNull RoomType type,
                                @NotNull @Positive Long basePrice) {
}
