package com.hotel.crs.management.it.reservation;

import com.hotel.crs.management.reservation.*;
import com.hotel.crs.management.room.DynamoDbRoomRepository;
import com.hotel.crs.management.room.Room;
import com.hotel.crs.management.room.RoomRepository;
import com.hotel.crs.test.AbstractIntegrationTest;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static java.time.Instant.now;
import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
public class DynamoDbReservationRepositoryIT extends AbstractIntegrationTest {
    private static final Room ROOM = Instancio.create(Room.class);
    @Autowired
    DynamoDbReservationRepository reservationRepository;
    @Autowired DynamoDbRoomRepository roomRepository;
    @Value("${aws.dynamodb.table-name}") String tableName;

    @BeforeAll
    static void setUp(@Autowired RoomRepository roomRepository) {
        roomRepository.createRoom(ROOM);
    }

    @Test
    @DisplayName("Create a valid reservation")
    void createReservation() {
        int totalInventory = 5;
        LocalDate checkIn = LocalDate.now();
        LocalDate checkOut = LocalDate.now().plusDays(2);

        List<LocalDate> reservationDates = checkIn.datesUntil(checkOut).toList();
        reservationDates.forEach( d -> roomRepository.createRoomInventory(ROOM.hotelId(), ROOM.type(), d, 1000, totalInventory, 5));

        Reservation reservation = createReservation(checkIn, checkOut);
        String idempotencyKey = createIdempotencyKey(reservation);

        assertDoesNotThrow(() -> reservationRepository.claimIdempotencyKey(idempotencyKey, reservation.reservationId(), reservation.paymentExpiration()));
        assertDoesNotThrow(() -> reservationRepository.createReservation(reservation, idempotencyKey));
        Optional<Reservation> receivedReservation = reservationRepository.getReservationById(reservation.reservationId());

        assertThat(receivedReservation).isNotEmpty();
        assertThat(receivedReservation.get().checkIn()).isEqualTo(reservation.checkIn());
        assertThat(receivedReservation.get().checkOut()).isEqualTo(reservation.checkOut());
        assertThat(receivedReservation.get().status()).isEqualTo(ReservationStatus.PENDING_PAYMENT);

        reservationDates.forEach(d -> assertThat(
                roomRepository.getRoomAvailableInventory(reservation.hotelId(), reservation.roomType(), d))
                .isNotEmpty()
                .get()
                .isEqualTo(totalInventory - 1));
    }

    @Test
    @DisplayName("Creation of reservation not enough inventory")
    void creationOfReservationNotEnoughInventory() {
        LocalDate checkIn = LocalDate.now();
        LocalDate dateWithZeroInventory = LocalDate.now().plusDays(2);
        LocalDate checkOut = LocalDate.now().plusDays(3);

        roomRepository.createRoomInventory(ROOM.hotelId(), ROOM.type(), checkIn, 1000, 2, 2);
        roomRepository.createRoomInventory(ROOM.hotelId(), ROOM.type(), dateWithZeroInventory,1000, 2, 0);
        roomRepository.createRoomInventory(ROOM.hotelId(), ROOM.type(), checkOut, 1000, 2, 1);

        Reservation reservation = createReservation(checkIn, checkOut);
        String idempotencyKey = createIdempotencyKey(reservation);

        assertThrows(ReservationConflictException.class, () -> reservationRepository.createReservation(reservation, idempotencyKey));
    }

    @Test
    @DisplayName("Claiming the same idempotency key more than once should result in Exception")
    void claimingTheSameIdempotencyKeyMoreThanOnceShouldResultInException() {
        LocalDate checkIn = LocalDate.now();
        LocalDate checkOut = LocalDate.now().plusDays(2);

        Reservation reservation = createReservation(checkIn, checkOut);
        String idempotencyKey = createIdempotencyKey(reservation);

        assertDoesNotThrow(() -> reservationRepository.claimIdempotencyKey(idempotencyKey, reservation.reservationId(), now().plusSeconds(10)));
        assertThrows(IdempotentOperationException.class, () -> reservationRepository.claimIdempotencyKey(idempotencyKey, reservation.reservationId(), now().plusSeconds(10)));

    }

    @Test
    @DisplayName("Cancel reservation")
    void cancelReservation() {
        Reservation reservation = createReservation(LocalDate.now(), LocalDate.now().plusDays(1));
        String idempotencyKey = createIdempotencyKey(reservation);
        assertDoesNotThrow(() -> reservationRepository.claimIdempotencyKey(idempotencyKey, reservation.reservationId(), reservation.paymentExpiration()));

        reservation.checkIn().datesUntil(reservation.checkOut()).forEach( d -> roomRepository.createRoomInventory(ROOM.hotelId(), ROOM.type(), d, 1000, 5, 5));

        assertDoesNotThrow(() -> reservationRepository.createReservation(reservation,  idempotencyKey));
        assertDoesNotThrow(() -> reservationRepository.cancelReservation(reservation));

        Optional<Reservation> updatedReservation = reservationRepository.getReservationById(reservation.reservationId());
        assertThat(updatedReservation).isNotEmpty();
        assertThat(updatedReservation.get().status()).isEqualTo(ReservationStatus.CANCELLED);
    }


    private static Reservation createReservation(LocalDate checkIn, LocalDate checkOut) {
        return Instancio.of(Reservation.class)
                .set(field(Reservation::hotelId), ROOM.hotelId())
                .set(field(Reservation::roomType), ROOM.type())
                .set(field(Reservation::checkIn), checkIn)
                .set(field(Reservation::checkOut), checkOut)
                .set(field(Reservation::status), ReservationStatus.PENDING_PAYMENT)
                .create();
    }

    private static String createIdempotencyKey(Reservation reservation) {
        return reservation.guestId() + " - " +
                reservation.hotelId() + " - " +
                reservation.roomType() + " - " +
                reservation.checkIn() + " - " +
                reservation.checkOut();
    }
}
