package com.hotel.crs.hydrator;

import com.hotel.crs.management.common.RoomWithDates;
import com.hotel.crs.room.search.SqlAvailableRoomRepository;
import com.hotel.crs.test.SqlRoomNightPriceAndAvailabilityRepository;
import com.hotel.crs.test.*;
import org.instancio.Instancio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static com.hotel.crs.management.common.EventType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@Import({SqlRoomNightPriceAndAvailabilityRepository.class, SqlAvailableRoomRepository.class})
public class SqlRoomNightProjectionRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    SqlRoomNightProjectionRepository roomNightProjectionRepository;

    @Autowired
    SqlAvailableRoomRepository sqlAvailableRoomRepository;

    @Autowired
    SqlRoomNightPriceAndAvailabilityRepository roomNightPriceAndAvailabilityRepository;

    @Test
    @DisplayName("Decrement availability of a room for the given dates")
    void decrementAvailabilityOfARoomForTheGivenDates() {
        RoomWithDates roomWithDates = Instancio.of(RoomWithDates.class)
                .set(field(RoomWithDates::begin), LocalDate.now())
                .set(field(RoomWithDates::end), LocalDate.now().plusDays(3))
                .create();

        addRoomAvailability(roomWithDates, 1000, 5);

        EventProjection eventProjection = new EventProjection("RESERVATION_CONFIRMED#9999", UUID.randomUUID(), RESERVATION_CONFIRMED, LocalDate.now().atStartOfDay());

        roomNightProjectionRepository.decrementAvailabilityOfRoom(eventProjection, roomWithDates);

        roomNightPriceAndAvailabilityRepository.getRoomAvailabilityCountInDateRange(roomWithDates)
                .forEach((_, count) -> assertThat(count).isEqualTo(4));
    }

    @Test
    @DisplayName("Increment availability of a room for the given dates")
    void incrementAvailabilityOfARoomForTheGivenDates() {
        RoomWithDates roomWithDates = Instancio.of(RoomWithDates.class)
                .set(field(RoomWithDates::begin), LocalDate.now())
                .set(field(RoomWithDates::end), LocalDate.now().plusDays(3))
                .create();

        addRoomAvailability(roomWithDates, 1000, 5);

        EventProjection reservationCreatedEvent = new EventProjection("RESERVATION_CONFIRMED#1234", UUID.randomUUID(), RESERVATION_CONFIRMED, LocalDate.now().atStartOfDay());
        roomNightProjectionRepository.decrementAvailabilityOfRoom(reservationCreatedEvent, roomWithDates);

        EventProjection reservationCancelledEvent = new EventProjection("RESERVATION_CANCELLED#1234", UUID.randomUUID(), RESERVATION_CANCELLED, LocalDate.now().atStartOfDay());
        roomNightProjectionRepository.incrementAvailabilityOfRoom(reservationCancelledEvent, roomWithDates);

        roomNightPriceAndAvailabilityRepository.getRoomAvailabilityCountInDateRange(roomWithDates)
                .forEach((_, count) -> assertThat(count).isEqualTo(5));
    }

    @Test
    @DisplayName("Update price of a room for the given dates")
    void updatePriceOfARoomForTheGivenDates() {
        RoomWithDates roomWithDates = Instancio.of(RoomWithDates.class)
                .set(field(RoomWithDates::begin), LocalDate.now())
                .set(field(RoomWithDates::end), LocalDate.now().plusDays(3))
                .create();

        int initialPrice = 1000;
        int updatedPrice = 2000;
        addRoomAvailability(roomWithDates, initialPrice, 5);

        EventProjection eventProjection = new EventProjection("RESERVATION_CONFIRMED#999999", UUID.randomUUID(), ROOM_PRICE_OVERRIDE, LocalDate.now().atStartOfDay());
        roomNightProjectionRepository.updatePriceOfRoom(eventProjection, roomWithDates, updatedPrice);

        roomNightPriceAndAvailabilityRepository.getRoomNightlyPriceInDateRange(roomWithDates)
                .forEach((date, price) -> assertThat(price).isEqualTo(updatedPrice));
    }

    private void addRoomAvailability(RoomWithDates roomWithDates, long nightlyPrice, int availabilityCount) {
        sqlAvailableRoomRepository.addNewAvailableRoom(roomWithDates, nightlyPrice, availabilityCount);
    }
}