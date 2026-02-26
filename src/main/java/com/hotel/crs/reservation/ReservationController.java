package com.hotel.crs.reservation;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@RestController
public final class ReservationController {
    private final ReservationServiceImpl reservationService;

    public ReservationController(ReservationServiceImpl reservationService) {
        this.reservationService = reservationService;
    }

    //    @PreAuthorize()
    @PostMapping("/reservations")
    public ResponseEntity<String> createReservation(@RequestBody CreateReservationDTO createReservationDTO) {
        return
                reservationService.createReservation(createReservationDTO)
                        .map(ResponseEntity::ok)
                        .orElseGet(() -> ResponseEntity.status(CONFLICT).build());
    }

//    @PreAuthorize()
    @PostMapping("/reservatons/{id}/cancel")
    public void cancelReservation(@PathVariable UUID id) {
        reservationService.cancelReservation(id);
    }

//    @PreAuthorize()
    @GetMapping("/reservations/{id}")
    public ResponseEntity<Reservation> getReservation(@PathVariable UUID id) {
        return reservationService.getReservation(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(NOT_FOUND).build());
    }
}
