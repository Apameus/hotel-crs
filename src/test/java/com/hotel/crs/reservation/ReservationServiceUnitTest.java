package com.hotel.crs.reservation;

import com.hotel.crs.payment.PaymentService;
import com.hotel.crs.room.RoomType;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public final class ReservationServiceUnitTest {
    private ReservationService reservationService;
    private ReservationRepository reservationRepository;
    private PaymentService paymentService;

    @BeforeEach
    void setup() {
        paymentService = Mockito.mock(PaymentService.class);
        reservationRepository = Mockito.mock(ReservationRepository.class);
        reservationService = new ReservationServiceImpl(paymentService, reservationRepository);
    }

    @Test
    @DisplayName("Create reservation test")
    void createReservationTest() {
        CreateReservationDTO dto =
                new CreateReservationDTO(UUID.randomUUID(), UUID.randomUUID(), RoomType.STANDARD,
                        LocalDate.now(), LocalDate.now().plusDays(5));

        String idempotencyKey = createIdempotencyKey(dto);
        when(reservationRepository.findReservationWithIdempotencyKey(idempotencyKey)).thenReturn(Optional.empty());

        String paymentIntent = "Payment_intent_example";
        when(paymentService.createPayment(eq(dto.guestId()), any(UUID.class), eq(idempotencyKey))).thenReturn(paymentIntent);

        Optional<String> returnedPaymentIntent = reservationService.createReservation(dto);

        assertThat(returnedPaymentIntent).isNotEmpty();
        assertThat(returnedPaymentIntent.get()).isEqualTo(paymentIntent);
    }

    @Test
    @DisplayName("Create reservation with already existing idempotency key")
    void createReservationWithAlreadyExistingIdempotencyKey() {
        CreateReservationDTO dto =
                new CreateReservationDTO(UUID.randomUUID(), UUID.randomUUID(), RoomType.STANDARD,
                        LocalDate.now(), LocalDate.now().plusDays(5));

        String idempotencyKey = createIdempotencyKey(dto);
        Reservation reservation = Instancio.create(Reservation.class);

        when(reservationRepository.findReservationWithIdempotencyKey(idempotencyKey)).thenReturn(Optional.of(reservation));

        Optional<String> returnedPaymentIntent = reservationService.createReservation(dto);
        assertThat(returnedPaymentIntent).isNotEmpty();
        assertThat(returnedPaymentIntent.get()).isEqualTo(reservation.payment_intent_id());
    }

    @Test
    @DisplayName("Create reservation with invalid dates")
    void createReservationWithInvalidDates() {
        CreateReservationDTO dto =
                new CreateReservationDTO(UUID.randomUUID(), UUID.randomUUID(), RoomType.STANDARD,
                        LocalDate.now(), LocalDate.now().minusDays(5));

        when(reservationRepository.findReservationWithIdempotencyKey(anyString())).thenReturn(Optional.empty());
        assertThat(reservationService.createReservation(dto)).isEmpty();
    }

    @Test
    @DisplayName("Create collision reservation should result in exception")
    void createCollisionReservationShouldResultInException() {
        CreateReservationDTO dto = Instancio.create(CreateReservationDTO.class);

        String paymentIntent = "Payment_intent_example";
        when(paymentService.createPayment(any(), any(UUID.class), any())).thenReturn(paymentIntent);

        doThrow(ReservationConflictException.class)
                .when(reservationRepository)
                .createReservation(any(), any(), any(), any(), any(), any(), any(), anyInt(), any());

        assertThrows(ReservationConflictException.class, () -> reservationService.createReservation(dto));

        verify(paymentService, times(1)).cancelPayment(paymentIntent);
    }

    @Test
    @DisplayName("Cancel an reservation in check in status should throw exception")
    void cancelAnReservationInCheckInStatusShouldThrowException() {
        UUID reservationId = UUID.randomUUID();

        Reservation reservation = Instancio.of(Reservation.class).set(field(Reservation::status), ReservationStatus.CHECKED_IN).create();

        when(reservationRepository.getReservationById(reservationId)).thenReturn(Optional.of(reservation));

        assertThrows(NotAllowedToCancelReservation.class, () -> reservationService.cancelReservation(reservationId));
    }

    @Test
    @DisplayName("Cancel reservation before check in status")
    void cancelReservationBeforeCheckInStatus() {
        UUID reservationId = UUID.randomUUID();
        Reservation reservation = Instancio.of(Reservation.class).set(field(Reservation::status), ReservationStatus.CONFIRMED).create();

        when(reservationRepository.getReservationById(reservationId)).thenReturn(Optional.of(reservation));
        assertDoesNotThrow(() -> reservationService.cancelReservation(reservationId));
    }


    private String createIdempotencyKey(CreateReservationDTO createReservationDTO) {
        return createReservationDTO.guestId() + " - " +
                createReservationDTO.hotelId() + " - " +
                createReservationDTO.roomType() + " - " +
                createReservationDTO.checkIn() + " - " +
                createReservationDTO.checkOut();
    }
}
