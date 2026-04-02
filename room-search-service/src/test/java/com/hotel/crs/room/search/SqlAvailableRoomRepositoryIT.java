package com.hotel.crs.room.search;


import com.hotel.crs.management.common.Room;
import com.hotel.crs.management.common.RoomType;
import com.hotel.crs.management.common.RoomWithDates;
import com.hotel.crs.test.AbstractIntegrationTest;
import com.hotel.crs.test.SqlRoomNightPriceAndAvailabilityRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@Import(SqlRoomNightPriceAndAvailabilityRepository.class)
public class SqlAvailableRoomRepositoryIT extends AbstractIntegrationTest {
    @Autowired
    SqlAvailableRoomRepository sqlAvailableRoomRepository;

    @Autowired
    SqlRoomNightPriceAndAvailabilityRepository roomNightProjectionProbe;

    static final LocalDate firstOperationalDate = LocalDate.of(2026, 6, 6);
    static final LocalDate lastOperationalDate = LocalDate.of(2026, 9, 1);
    static final LocalDate checkIn = LocalDate.of(2026, 7, 3);
    static final LocalDate checkOut = LocalDate.of(2026, 7, 10);
    UUID hotelId = UUID.randomUUID();

    @Test
    @DisplayName("Search all available rooms of a given hotel id in the specified period")
    void searchAllAvailableRoomsOfGivenHotelTheSpecifiedPeriod() {
        addRoomAvailability(hotelId, RoomType.DELUXE, firstOperationalDate, lastOperationalDate);
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate);
        addRoomAvailability(hotelId, RoomType.SUITE, firstOperationalDate, lastOperationalDate);

        List<Room> availableRooms = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                checkIn,
                checkOut,
                List.of(),
                1,
                10
        );

        assertThat(availableRooms.size()).isEqualTo(3);
    }

    @Test
    @DisplayName("Search Deluxe available rooms of given hotel id at the specified period")
    void searchDeluxeAvailableRoomsOfGivenHotelIdAtTheSpecifiedPeriod() {
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate);
        addRoomAvailability(hotelId, RoomType.DELUXE, firstOperationalDate, lastOperationalDate);
        addRoomAvailability(hotelId, RoomType.SUITE, firstOperationalDate, lastOperationalDate);

        LocalDate checkIn = LocalDate.of(2026, 7, 3);
        LocalDate checkOut = LocalDate.of(2026, 7, 10);

        List<Room> availableRooms = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                checkIn,
                checkOut,
                List.of(new RoomFilterCondition.OfRoomType(RoomType.DELUXE)),
                1,
                10
        );

        assertThat(availableRooms.size()).isEqualTo(1);
        assertThat(availableRooms.getFirst().type()).isEqualTo(RoomType.DELUXE);
    }

    @Test
    @DisplayName("Search available rooms based on min price")
    void searchAvailableRoomsBasedOnMinPrice() {
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate, 100);
        addRoomAvailability(hotelId, RoomType.DELUXE, firstOperationalDate, lastOperationalDate, 200);
        addRoomAvailability(hotelId, RoomType.SUITE, firstOperationalDate, lastOperationalDate, 300);

        int requestedDates = (int) checkIn.datesUntil(checkOut).count();
        int minRequestedPrice = 200 * requestedDates;

        List<Room> availableRooms = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                checkIn,
                checkOut,
                List.of(new RoomFilterCondition.OfMinPrice(minRequestedPrice)),
                1,
                10
        );

        assertThat(availableRooms.size()).isEqualTo(2);
        availableRooms.forEach(r -> assertThat(r.price()).isGreaterThanOrEqualTo(minRequestedPrice));
    }

    @Test
    @DisplayName("Search available rooms based on max price")
    void searchAvailableRoomsBasedOnMaxPrice() {
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate, 100);
        addRoomAvailability(hotelId, RoomType.DELUXE, firstOperationalDate, lastOperationalDate, 200);
        addRoomAvailability(hotelId, RoomType.SUITE, firstOperationalDate, lastOperationalDate, 300);

        int requestedDates = (int) checkIn.datesUntil(checkOut).count();
        int maxRequestedPrice = 200 * requestedDates;

        List<Room> availableRooms = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                checkIn,
                checkOut,
                List.of(new RoomFilterCondition.OfMaxPrice(maxRequestedPrice)),
                1,
                10
        );

        assertThat(availableRooms.size()).isEqualTo(2);
        availableRooms.forEach(r -> assertThat(r.price()).isLessThanOrEqualTo(maxRequestedPrice));
    }

    @Test
    @DisplayName("Search available rooms based on price range")
    void searchAvailableRoomsBasedOnPriceRange() {
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate, 100);
        addRoomAvailability(hotelId, RoomType.DELUXE, firstOperationalDate, lastOperationalDate, 200);
        addRoomAvailability(hotelId, RoomType.SUITE, firstOperationalDate, lastOperationalDate, 300);

        int requestedDates = (int) checkIn.datesUntil(checkOut).count();
        int minRequestedPrice = 150 * requestedDates;
        int maxRequestedPrice = 250 * requestedDates;

        List<Room> availableRooms = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                checkIn,
                checkOut,
                List.of(new RoomFilterCondition.OfMaxPrice(maxRequestedPrice),
                        new RoomFilterCondition.OfMinPrice(minRequestedPrice)),
                1,
                10
        );

        assertThat(availableRooms.size()).isEqualTo(1);
        availableRooms.forEach(r -> assertThat(r.price()).isLessThanOrEqualTo(maxRequestedPrice).isGreaterThanOrEqualTo(minRequestedPrice));
    }

    @Test
    @DisplayName("Update room price test")
    void updateRoomPriceTest() {
        UUID hotelId = UUID.randomUUID();
        LocalDate firstOperationalDate = LocalDate.of(2026, 6, 1);
        LocalDate lastOperationalDate = LocalDate.of(2026, 7, 31);

        int initialNightlyPrice = 100;
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate, initialNightlyPrice);

        int updatedNightlyPrice = 200;
        LocalDate priceUpdateStartDate = LocalDate.of(2026, 6, 1);
        LocalDate priceUpdateEndDate = LocalDate.of(2026, 6, 29);
        sqlAvailableRoomRepository.updateRoomPrice(new RoomWithDates(hotelId, RoomType.STANDARD, priceUpdateStartDate, priceUpdateEndDate), updatedNightlyPrice);

        //todo: checkOut date are consider exclusive
        List<Room> roomWithUpdatedPrice = sqlAvailableRoomRepository.getAvailableRoomsWithConditions(
                hotelId,
                priceUpdateStartDate,
                priceUpdateEndDate.plusDays(1),
                List.of(),
                1,
                10
        );

        int updatedPricePeriod = (int) priceUpdateStartDate.datesUntil(priceUpdateEndDate.plusDays(1)).count();
        assertThat(roomWithUpdatedPrice.getFirst().price()).isEqualTo(updatedNightlyPrice * updatedPricePeriod);
    }


    @Test
    @DisplayName("Decrement room availability count test")
    void decrementRoomAvailabilityCountTest() {
        UUID hotelId = UUID.randomUUID();
        LocalDate firstOperationalDate = LocalDate.of(2026, 6, 1);
        LocalDate lastOperationalDate = LocalDate.of(2026, 7, 31);

        RoomWithDates roomWithOperationalDates = new RoomWithDates(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate);

        int initialAvailabilityCount = 5;
        addRoomAvailability(hotelId, RoomType.STANDARD, firstOperationalDate, lastOperationalDate, 100, initialAvailabilityCount);

        LocalDate decrementStartDate = LocalDate.of(2026, 6, 1);
        LocalDate decrementEndDate = LocalDate.of(2026, 6, 29);

        RoomWithDates roomWithDecrementedInventoryDates = new RoomWithDates(hotelId, RoomType.STANDARD, decrementStartDate, decrementEndDate);
        sqlAvailableRoomRepository.decrementRoomAvailabilityCount(roomWithDecrementedInventoryDates);

        roomNightProjectionProbe.getRoomAvailabilityCountInDateRange(roomWithOperationalDates)
                .forEach((date, availability) -> {
                    if (date.isEqual(decrementStartDate) || date.isEqual(decrementEndDate) ||
                            date.isAfter(decrementStartDate) && date.isBefore(decrementEndDate)) {
                        assertThat(availability).isEqualTo(initialAvailabilityCount - 1);
                    }
                    else {
                        assertThat(availability).isEqualTo(initialAvailabilityCount);
                    }
                });

    }


    //    ***************** HELPERS *********************
    private void addRoomAvailability(UUID hotelId, RoomType roomType, LocalDate firstOperationalDate, LocalDate lastOperationalDate) {
        addRoomAvailability(hotelId, roomType, firstOperationalDate, lastOperationalDate, 1000);
    }

    private void addRoomAvailability(UUID hotelId, RoomType roomType, LocalDate firstOperationalDate, LocalDate lastOperationalDate, long nightlyPrice) {
        addRoomAvailability(hotelId, roomType, firstOperationalDate, lastOperationalDate, nightlyPrice, 5);
    }

    private void addRoomAvailability(UUID hotelId, RoomType roomType, LocalDate firstOperationalDate, LocalDate lastOperationalDate, long nightlyPrice, int availabilityCount) {
        sqlAvailableRoomRepository.addNewAvailableRoom(
                new RoomWithDates(
                        hotelId,
                        roomType,
                        firstOperationalDate,
                        lastOperationalDate
                ),
                nightlyPrice,
                availabilityCount
        );
    }

}
