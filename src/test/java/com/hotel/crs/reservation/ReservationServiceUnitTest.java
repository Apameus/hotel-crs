package com.hotel.crs.reservation;

import com.hotel.crs.payment.PaymentService;
import com.hotel.crs.room.RoomType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

public final class ReservationServiceUnitTest {
    private ReservationService reservationService;
    private ReservationRepository reservationRepository;
    private PaymentService paymentService;

    @Test
    @DisplayName("Create reservation test")
    void createReservationTest() {
        paymentService = Mockito.mock(PaymentService.class);
        reservationRepository = Mockito.mock(ReservationRepository.class);
        reservationService = new ReservationServiceImpl(paymentService, reservationRepository);

        CreateReservationDTO dto =
                new CreateReservationDTO(UUID.randomUUID(), UUID.randomUUID(), RoomType.STANDARD,
                        LocalDate.now(), LocalDate.now().plus(5, ChronoUnit.DAYS));

        String idempotencyKey = createIdempotencyKey(dto);
        when(reservationRepository.findReservationWithIdempotencyKey(idempotencyKey)).thenReturn(Optional.empty());

        String paymentIntent = "Payment_intent_example";
        when(paymentService.createPayment(eq(dto.guestId()), any(UUID.class), eq(idempotencyKey))).thenReturn(paymentIntent);

        Optional<String> returnedPaymentIntent = reservationService.createReservation(dto);

        assertThat(returnedPaymentIntent).isNotEmpty();
        assertThat(returnedPaymentIntent.get()).isEqualTo(paymentIntent);
    }


    private String createIdempotencyKey(CreateReservationDTO createReservationDTO) {
        return createReservationDTO.guestId() + " - " +
                createReservationDTO.hotelId() + " - " +
                createReservationDTO.roomType() + " - " +
                createReservationDTO.checkIn() + " - " +
                createReservationDTO.checkOut();
    }
}
