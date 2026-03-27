package com.hotel.crs.management.reservation;

import com.hotel.crs.management.NotFoundException;
import com.hotel.crs.management.payment.PaymentService;
import com.hotel.crs.management.room.RoomPricingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReservationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReservationService.class.getName());
    private final ReservationRepository reservationRepository;
    private final PaymentService paymentService;
    private final RoomPricingService roomPricingService;
    private final int paymentExpiryWindowInMinutes;

    public ReservationService(ReservationRepository reservationRepository, PaymentService paymentService, RoomPricingService roomPricingService,
                              @Value("${reservation.payment-expiration-minutes}") int paymentExpiryWindowInMinutes) {
        this.reservationRepository = reservationRepository;
        this.paymentService = paymentService;
        this.roomPricingService = roomPricingService;
        this.paymentExpiryWindowInMinutes = paymentExpiryWindowInMinutes;
    }

    @Autowired
    public ReservationService(ReservationRepository reservationRepository, PaymentService paymentService, RoomPricingService roomPricingService) {
        this.paymentService = paymentService;
        this.roomPricingService = roomPricingService;
        this.reservationRepository = reservationRepository;
        paymentExpiryWindowInMinutes = 10;
    }


    public Optional<CreateReservationResponse> createReservation(CreateReservationRequest createReservationRequest) throws ReservationConflictException {
        UUID reservationID = UUID.randomUUID();
        String idempotencyKey = createIdempotencyKey(createReservationRequest);
        Instant expiration = Instant.now().plus(paymentExpiryWindowInMinutes, ChronoUnit.MINUTES);

        try {
            reservationRepository.claimIdempotencyKey(idempotencyKey, reservationID, expiration);
        } catch (IdempotentOperationException e) {
            LOGGER.warn("Reservation already exists with idempotency key {}", idempotencyKey);
            Optional<IdempotencyStatus> idempotencyStatus = reservationRepository.getIdempotencyStatus(idempotencyKey);
            if (idempotencyStatus.isEmpty()) {
                throw new IllegalStateException("Idempotency status is empty");
            }
            if (IdempotencyStatus.COMPLETED.name().equals(idempotencyStatus.get().name())) {
                Optional<Reservation> existingReservation = reservationRepository.getReservationByIdempotencyKey(idempotencyKey);
                if (existingReservation.isEmpty()) {
                    throw new IllegalStateException("Idempotency record with status COMPLETED but without mapping reservation!");
                }
                return Optional.of(new CreateReservationResponse(existingReservation.get(), existingReservation.get().paymentIntentId()));
            }
        }

        String paymentIntentId = paymentService.createPayment(createReservationRequest.guestId(), reservationID, idempotencyKey);
        long totalCost = roomPricingService.fetchTotalCostOfReservation(createReservationRequest.hotelId(), createReservationRequest.roomType(), createReservationRequest.checkIn(), createReservationRequest.checkOut());
        Reservation reservation = new Reservation(reservationID, createReservationRequest.guestId(), createReservationRequest.hotelId(),
                createReservationRequest.roomType(), createReservationRequest.checkIn(), createReservationRequest.checkOut(), ReservationStatus.PENDING_PAYMENT,
                totalCost, paymentIntentId, expiration);

        try {
            reservationRepository.createReservation(reservation, idempotencyKey);
        } catch (ReservationConflictException e) {
            LOGGER.warn("Conflict on reservation with id {}", reservationID, e);
            paymentService.cancelPayment(paymentIntentId);
            throw e;
        }

        //todo: Update Read-Model
        return Optional.of(new CreateReservationResponse(reservation, paymentIntentId));
    }

    public void cancelReservation(UUID reservationId) throws NotAllowedToCancelReservation, NotFoundException {
        Optional<Reservation> existingReservation = reservationRepository.getReservationById(reservationId);
        if (existingReservation.isEmpty()) {
            LOGGER.warn("Reservation with id {} does not exist", reservationId);
            throw new NotFoundException("Reservation with id " + reservationId + " does not exist");
        }

        ReservationStatus status = existingReservation.get().status();
        switch (status) {
            case PENDING_PAYMENT, CONFIRMED, CANCELLED, EXPIRED -> {}
            case CHECKED_IN, CHECKED_OUT -> {
                LOGGER.warn("Not able to cancel reservation with id {}, because the status is already {}", reservationId, status);
                throw new NotAllowedToCancelReservation(status);
            }
        }

        reservationRepository.cancelReservation(existingReservation.get());
    }

    public Optional<Reservation> getReservation(UUID reservationId) {
        return reservationRepository.getReservationById(reservationId);
    }

    public void checkInReservation(UUID reservationId) throws NotFoundException, ReservationStatusException {
        reservationRepository.updateReservationStatus(reservationId, ReservationStatus.CHECKED_IN, ReservationStatus.CONFIRMED);
    }

    public void checkOutReservation(UUID reservationId) throws NotFoundException, ReservationStatusException {
        reservationRepository.updateReservationStatus(reservationId, ReservationStatus.CHECKED_OUT, ReservationStatus.CHECKED_IN);
    }



    private String createIdempotencyKey(CreateReservationRequest createReservationRequest) {
        return createReservationRequest.guestId() + " - " +
                createReservationRequest.hotelId() + " - " +
                createReservationRequest.roomType() + " - " +
                createReservationRequest.checkIn() + " - " +
                createReservationRequest.checkOut();
    }

}
