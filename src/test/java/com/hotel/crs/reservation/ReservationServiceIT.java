package com.hotel.crs.reservation;

import com.hotel.crs.payment.PaymentService;
import com.hotel.crs.room.Room;
import com.hotel.crs.room.RoomPricingService;
import com.hotel.crs.room.RoomRepository;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.lifecycle.Startables;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.io.File;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static com.hotel.crs.reservation.ReservationStatus.*;
import static java.lang.Thread.sleep;
import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
public class ReservationServiceIT {
    private static final Room ROOM = Instancio.create(Room.class);

    @Autowired ReservationService reservationService;
    @Autowired ReservationRepository reservationRepository;
    @MockitoBean PaymentService paymentService;
    @Autowired RoomPricingService roomPricingService;
    @Autowired DynamoDbClient dynamoDbClient;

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
    static void setup(@Autowired RoomRepository roomRepository) {
        roomRepository.createRoom(ROOM);
        roomRepository.createRoomInventory(ROOM, LocalDate.now(), 5, 5);
        roomRepository.createRoomInventory(ROOM, LocalDate.now().plusDays(1), 5, 5);
    }

    @Test
    @DisplayName("Dual create reservation request should be handled as idempotent")
    void dualCreateReservationRequestShouldBeHandledAsIdempotent() {
        CreateReservationRequest request = createRequest();
        when(paymentService.createPayment(any(UUID.class), any(UUID.class), anyString())).thenReturn("Payment_Intent_Id");

        Optional<CreateReservationResponse> response = assertDoesNotThrow(() -> reservationService.createReservation(request));
        Optional<CreateReservationResponse> secondResponse = assertDoesNotThrow(() -> reservationService.createReservation(request));

        assertThat(response.get().reservation().reservationId())
                .isEqualTo(secondResponse.get().reservation().reservationId());
    }

    @Test
    @DisplayName("Cancel reservation test")
    void cancelReservationTest() {
        Optional<CreateReservationResponse> response = assertDoesNotThrow(this::createReservation);
        assertDoesNotThrow(() -> reservationService.cancelReservation(response.get().reservation().reservationId()));

        Optional<Reservation> canceledReservation = reservationService.getReservation(response.get().reservation().reservationId());
        assertThat(canceledReservation).isPresent();
        assertThat(canceledReservation.get().status()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    @DisplayName("Valid check-in & check-out  reservation")
    void validCheckInReservation() {
        Optional<CreateReservationResponse> response = assertDoesNotThrow(this::createReservation);
        assertDoesNotThrow(() -> reservationRepository.updateReservationStatus(response.get().reservation().reservationId(), CONFIRMED, PENDING_PAYMENT));

        assertDoesNotThrow(() -> reservationService.checkInReservation(response.get().reservation().reservationId()));

        Optional<Reservation> checkedInReservation = reservationService.getReservation(response.get().reservation().reservationId());
        assertThat(checkedInReservation).isPresent();
        assertThat(checkedInReservation.get().status()).isEqualTo(CHECKED_IN);

        assertDoesNotThrow(() -> reservationService.checkOutReservation(response.get().reservation().reservationId()));

        Optional<Reservation> checkedOutReservation = reservationService.getReservation(response.get().reservation().reservationId());
        assertThat(checkedOutReservation).isPresent();
        assertThat(checkedOutReservation.get().status()).isEqualTo(CHECKED_OUT);
    }

    @Test
    @DisplayName("Check-in reservation from different status than 'CONFIRMED' should result in Exception")
    void checkInReservationFromDifferentStatusThanConfirmedShouldResultInException() {
        Optional<CreateReservationResponse> response = assertDoesNotThrow(this::createReservation);

        assertThrows(ReservationStatusException.class, () -> reservationService.checkInReservation(response.get().reservation().reservationId()));
    }


    @Test
    @DisplayName("Check-out reservation from different status than 'CHECKED-IN' should result in Exception")
    void checkOutReservationFromDifferentStatusThanCheckInShouldResultInException() {
        Optional<CreateReservationResponse> response = assertDoesNotThrow(this::createReservation);

        assertThrows(ReservationStatusException.class, () -> reservationService.checkOutReservation(response.get().reservation().reservationId()));
    }


    // *********************************** HELPERS ***************************************
    private static CreateReservationRequest createRequest() {
        return new CreateReservationRequest(UUID.randomUUID(), ROOM.hotelId(), ROOM.type(), LocalDate.now(), LocalDate.now().plusDays(1));
    }

    private Optional<CreateReservationResponse> createReservation() throws ReservationConflictException {
        CreateReservationRequest request = createRequest();
        when(paymentService.createPayment(any(UUID.class), any(UUID.class), anyString())).thenReturn("Payment_Intent_Id");

        return reservationService.createReservation(request);
    }
}
