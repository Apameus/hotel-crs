package com.hotel.crs.management.payment;

import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public  class PaymentServiceImpl implements PaymentService {
    @Override
    public String createPayment(UUID guestId, UUID reservationId, String idempotencyKey) {
        return "";
    }

    @Override
    public void cancelPayment(String paymentIntentId) {

    }
}
