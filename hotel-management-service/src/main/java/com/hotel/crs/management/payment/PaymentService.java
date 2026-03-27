package com.hotel.crs.management.payment;

import java.util.UUID;

public interface PaymentService {

    String createPayment(UUID guestId, UUID reservationId, String idempotencyKey);
    void cancelPayment(String paymentIntentId);
}
