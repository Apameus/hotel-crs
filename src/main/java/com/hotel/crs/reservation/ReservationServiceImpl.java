package com.hotel.crs.reservation;

import com.hotel.crs.payment.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public final class ReservationServiceImpl implements ReservationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReservationServiceImpl.class.getName());
    private final ReservationRepository reservationRepository;
    private final PaymentService paymentService;
    private final int PAYMENT_EXPIRY_WINDOW_IN_MINUTES;

    public ReservationServiceImpl(ReservationRepository reservationRepository, PaymentService paymentService, int paymentExpiryWindowInMinutes) {
        this.reservationRepository = reservationRepository;
        this.paymentService = paymentService;
        PAYMENT_EXPIRY_WINDOW_IN_MINUTES = paymentExpiryWindowInMinutes;
    }

    public ReservationServiceImpl(PaymentService paymentService, ReservationRepository reservationRepository) {
        this.paymentService = paymentService;
        this.reservationRepository = reservationRepository;
        PAYMENT_EXPIRY_WINDOW_IN_MINUTES = 10;
    }

    @Override
    public Optional<String> createReservation(CreateReservationDTO createReservationDTO) {
        String idempotencyKey = createIdempotencyKey(createReservationDTO);
        Optional<Reservation> existingReservation = reservationRepository.findReservationWithIdempotencyKey(idempotencyKey);

        if (existingReservation.isPresent()) {
            LOGGER.warn("Reservation already exists with idempotency key {}", idempotencyKey);
            return Optional.ofNullable(existingReservation.get().payment_intent_id());
        }

        if (!datesAreValid(createReservationDTO.checkIn(), createReservationDTO.checkOut())){
            LOGGER.warn("Invalid dates: check in {}, check out {}", createReservationDTO.checkIn(), createReservationDTO.checkOut());
            return Optional.empty();
        }

        UUID reservationID = UUID.randomUUID();
        String paymentIntentId = paymentService.createPayment(createReservationDTO.guestId(), reservationID, idempotencyKey);

        try {
            // Transact Write on Reservations & Decrement inventory
            reservationRepository.createReservation(reservationID, createReservationDTO.guestId(), createReservationDTO.hotelId(), createReservationDTO.checkIn(), createReservationDTO.checkOut(), ReservationStatus.PENDING_PAYMENT, paymentIntentId, PAYMENT_EXPIRY_WINDOW_IN_MINUTES, idempotencyKey);
        } catch (ReservationConflictException e) {
            LOGGER.warn("Conflict on reservation with id {}, error {}", reservationID, e.getMessage());
            paymentService.cancelPayment(paymentIntentId);
            throw e;
        }

        //todo: Update Read-Model

        return Optional.of(paymentIntentId);
    }

    @Override
    public void cancelReservation(UUID reservationId) {
        // find reservation & check status
        Optional<Reservation> existingReservation = reservationRepository.getReservationById(reservationId);
        if (existingReservation.isEmpty()) {
            LOGGER.warn("Reservation with id {} does not exist", reservationId);
            return;
        }

        ReservationStatus status = existingReservation.get().status();
        switch (status) {
            case PENDING_PAYMENT, CONFIRMED, CANCELLED, EXPIRED -> {}
            case CHECKED_IN, CHECKED_OUT -> {
                LOGGER.warn("Not able to cancel reservation with id {}, because the status is already {}", reservationId, status);
                throw new NotAllowedToCancelReservation(status);
            }
        }

        reservationRepository.cancelReservation(reservationId);
    }

    @Override
    public Optional<Reservation> getReservation(UUID reservationId) {
        return reservationRepository.getReservationById(reservationId);
    }

    private String createIdempotencyKey(CreateReservationDTO createReservationDTO) {
        return createReservationDTO.guestId() + " - " +
                createReservationDTO.hotelId() + " - " +
                createReservationDTO.roomType() + " - " +
                createReservationDTO.checkIn() + " - " +
                createReservationDTO.checkOut();
    }

    private boolean datesAreValid(LocalDate checkIn, LocalDate checkOut) {
        return checkIn.isBefore(checkOut);
    }
}
