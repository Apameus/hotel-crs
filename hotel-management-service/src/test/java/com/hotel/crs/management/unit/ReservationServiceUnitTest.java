package com.hotel.crs.management.unit;

import com.hotel.crs.management.payment.PaymentService;
import com.hotel.crs.management.reservation.*;
import com.hotel.crs.management.room.RoomPricingService;
import com.hotel.crs.management.room.RoomType;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import java.time.LocalDate;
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
        RoomPricingService roomPricingService = Mockito.mock(RoomPricingService.class);
        reservationService = new ReservationService(reservationRepository, paymentService, roomPricingService);
    }

    @Test
    @DisplayName("Create reservation test")
    void createReservationTest() throws ReservationConflictException {
        CreateReservationRequest dto =
                new CreateReservationRequest(UUID.randomUUID(), UUID.randomUUID(), RoomType.STANDARD,
                        LocalDate.now(), LocalDate.now().plusDays(5));

        String idempotencyKey = createIdempotencyKey(dto);
        when(reservationRepository.getReservationByIdempotencyKey(idempotencyKey)).thenReturn(Optional.empty());

        String paymentIntent = "Payment_intent_example";
        when(paymentService.createPayment(eq(dto.guestId()), any(UUID.class), eq(idempotencyKey))).thenReturn(paymentIntent);

        Optional<CreateReservationResponse> response = reservationService.createReservation(dto);

        assertThat(response).isNotEmpty();
        assertThat(response.get().paymentIntentId()).isEqualTo(paymentIntent);
    }

    @Test
    @DisplayName("Create reservation with already existing idempotency key")
    void createReservationWithAlreadyExistingIdempotencyKey() throws ReservationConflictException {
        CreateReservationRequest request = Instancio.of(CreateReservationRequest.class)
                        .set(field(CreateReservationRequest::checkIn), LocalDate.now())
                        .set(field(CreateReservationRequest::checkOut), LocalDate.now().plusDays(5))
                        .create();

        String paymentIntent = "payment-123";

        String idempotencyKey = createIdempotencyKey(request);
        Reservation reservation = Instancio.of(Reservation.class)
                .set(field(Reservation::paymentIntentId), paymentIntent)
                .create();

        when(reservationRepository.getReservationByIdempotencyKey(idempotencyKey)).thenReturn(Optional.of(reservation));
        when(paymentService.createPayment(any(), any(), eq(idempotencyKey))).thenReturn(paymentIntent);

        Optional<CreateReservationResponse> reseponse = reservationService.createReservation(request);
        assertThat(reseponse).isNotEmpty();
        assertThat(reseponse.get().paymentIntentId()).isEqualTo(reservation.paymentIntentId());
    }

    @Test
    @DisplayName("Create collision reservation should result in exception")
    void createCollisionReservationShouldResultInException() throws ReservationConflictException, IdempotentOperationException {
        CreateReservationRequest createReservationRequest = Instancio.create(CreateReservationRequest.class);

        String paymentIntent = "Payment_intent_example";
        when(paymentService.createPayment(any(), any(UUID.class), any())).thenReturn(paymentIntent);

        doThrow(ReservationConflictException.class)
                .when(reservationRepository)
                .createReservation(any(Reservation.class), anyString());

        assertThrows(ReservationConflictException.class, () -> reservationService.createReservation(createReservationRequest));

        verify(paymentService, times(1)).cancelPayment(paymentIntent);
    }

    @Test
    @DisplayName("Cancel an reservation after confirmed status should throw exception")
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


    private String createIdempotencyKey(CreateReservationRequest createReservationRequest) {
        return createReservationRequest.guestId() + " - " +
                createReservationRequest.hotelId() + " - " +
                createReservationRequest.roomType() + " - " +
                createReservationRequest.checkIn() + " - " +
                createReservationRequest.checkOut();
    }
}
