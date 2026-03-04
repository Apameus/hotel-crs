package com.hotel.crs.reservation;

import com.hotel.crs.config.AwsConfig;
import com.hotel.crs.room.DynamoDbRoomRepository;
import com.hotel.crs.room.Room;
import com.hotel.crs.room.RoomRepository;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.lifecycle.Startables;

import java.io.File;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static java.lang.Thread.sleep;
import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, classes = {DynamoDbReservationRepository.class, DynamoDbRoomRepository.class, AwsConfig.class})
public class DynamoDbReservationRepositoryIT {
    private static final Room ROOM = Instancio.create(Room.class);
    @Autowired DynamoDbReservationRepository reservationRepository;
    @Autowired DynamoDbRoomRepository roomRepository;
    @Value("${dynamodb.table-name}") String tableName;

    @Container
    static final ComposeContainer COMPOSE_CONTAINER = new ComposeContainer(new File("docker-compose.yaml"));

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        Startables.deepStart(COMPOSE_CONTAINER);
        ContainerState container = COMPOSE_CONTAINER.getContainerByServiceName("dynamodb").orElseThrow();
        assertDoesNotThrow(() -> sleep(3000));
        registry.add("dynamodb.endpoint", () -> "http://" + container.getHost() + ":" + container.getBoundPortNumbers().getFirst());
    }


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
        reservationDates.forEach( d -> roomRepository.createRoomInventory(ROOM, d, totalInventory, 5));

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

        roomRepository.createRoomInventory(ROOM, checkIn, 2, 2);
        roomRepository.createRoomInventory(ROOM, dateWithZeroInventory, 2, 0);
        roomRepository.createRoomInventory(ROOM, checkOut, 2, 1);

        Reservation reservation = createReservation(checkIn, checkOut);
        String idempotencyKey = createIdempotencyKey(reservation);

        assertThrows(ReservationConflictException.class, () -> reservationRepository.createReservation(reservation, idempotencyKey));
    }

    @Test
    @DisplayName("Create double-reservation should be handled as idempotent")
    void createDoubleReservationShouldBeHandledAsIdempotent() {
        int totalInventory = 5;
        LocalDate checkIn = LocalDate.now();
        LocalDate checkOut = LocalDate.now().plusDays(2);

        List<LocalDate> reservationDates = checkIn.datesUntil(checkOut).toList();
        reservationDates.forEach( d -> roomRepository.createRoomInventory(ROOM, d, totalInventory, 5));

        Reservation reservation = createReservation(checkIn, checkOut);
        String idempotencyKey = createIdempotencyKey(reservation);


    }

    @Test
    @DisplayName("Cancel reservation")
    void cancelReservation() {
        Reservation reservation = createReservation(LocalDate.now(), LocalDate.now().plusDays(1));
        String idempotencyKey = createIdempotencyKey(reservation);
        assertDoesNotThrow(() -> reservationRepository.claimIdempotencyKey(idempotencyKey, reservation.reservationId(), reservation.paymentExpiration()));

        reservation.checkIn().datesUntil(reservation.checkOut()).forEach( d -> roomRepository.createRoomInventory(ROOM, d, 5, 5));

        assertDoesNotThrow(() -> reservationRepository.createReservation(reservation,  idempotencyKey));
        assertDoesNotThrow(() -> reservationRepository.cancelReservation(reservation));

        Optional<Reservation> updatedReservation = reservationRepository.getReservationById(reservation.reservationId());
        assertThat(updatedReservation).isNotEmpty();
        assertThat(updatedReservation.get().status()).isEqualTo(ReservationStatus.CANCELLED);
    }


    private static Reservation createReservation(LocalDate checkIn, LocalDate checkOut) {
        return Instancio.of(Reservation.class)
                .set(field(Reservation::hotelId), ROOM.hotelId())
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
