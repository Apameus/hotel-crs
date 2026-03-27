package com.hotel.crs.management.reservation;

import com.hotel.crs.management.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/reservations")
public final class ReservationController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReservationController.class.getName());
    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    //    @PreAuthorize()
    @PostMapping
    public ResponseEntity<CreateReservationResponse> createReservation(@RequestBody CreateReservationRequest createReservationRequest) throws ReservationConflictException {
        if (!datesAreValid(createReservationRequest.checkIn(), createReservationRequest.checkOut())){
            return ResponseEntity.badRequest().build();
        }

        return reservationService.createReservation(createReservationRequest)
                        .map(ResponseEntity::ok)
                        .orElseGet(() -> ResponseEntity.status(CONFLICT).build());
    }

//    @PreAuthorize()
    @PostMapping("/{id}/cancel")
    public void cancelReservation(@PathVariable UUID id) throws NotAllowedToCancelReservation, NotFoundException { //todo: Refactor rejection message
        reservationService.cancelReservation(id);
    }

//    @PreAuthorize()
    @GetMapping("/{id}")
    public ResponseEntity<Reservation> getReservation(@PathVariable UUID id) {
        return reservationService.getReservation(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(NOT_FOUND).build());
    }




    private boolean datesAreValid(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn.isBefore(checkOut)){
            LOGGER.warn("Invalid dates: check in {}, check out {}", checkIn, checkOut);
            return false;
        }
        long reservationPeriodDays = checkIn.datesUntil(checkOut).count();
        if (reservationPeriodDays > 90){
            LOGGER.warn("Reservation period ({}) is greater than max allowed ({})", reservationPeriodDays, 90);
            return false;
        }
        return true;
    }
}
