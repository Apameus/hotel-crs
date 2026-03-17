## Payment Service

The Payment Service owns payment processing and external payment-provider integration.

Its responsibility is to initiate reservation payments, handle payment outcomes, and publish payment-related domain events for downstream processing. It does not own reservation persistence or read-model updates.

**Responsibilities**
- Initiate payment flows for reservations
- Integrate with Stripe for payment execution
- Publish payment outcome events to **Amazon SQS FIFO**
- Execute refunds.
- Remain isolated from reservation-state ownership and read-model projection logic

**Primary dependencies**
- **Stripe** for external payment execution
- **Amazon SQS FIFO** for asynchronous event publishing

---

## Role in the Architecture

The Payment Service acts as the system boundary for payment concerns.

It is intentionally narrow in scope. It does not directly confirm reservations, decrement room availability, or update search-facing data. Instead, once payment succeeds, it publishes a `reservationPaymentConfirmed` event.
That event is later consumed by the **Data Hydrator**, which revalidates the latest reservation state in DynamoDB before deciding whether the reservation should be confirmed or refunded. 

This separation keeps payment-provider integration clean and prevents external payment logic from being coupled to internal persistence updates.

---

## Core Flow

A typical payment-confirmation flow works as follows:

1. A reservation enters a pending payment state
2. The Payment Service initiates the payment through Stripe
3. When payment succeeds, the service publishes a `reservationPaymentConfirmed` event to **Amazon SQS FIFO**
4. The **Data Hydrator Service** consumes the event asynchronously
5. The hydrator checks the reservation in DynamoDB
6. If the reservation is still valid and not cancelled, it updates the reservation status to `CONFIRMED`
7. If the reservation is already `CANCELLED`, the system proceeds with a refund

This means payment success alone is not enough to finalize the reservation. Final confirmation depends on validation of the latest business state.

---

## Published Event

### reservationPaymentConfirmed

Published when a reservation payment succeeds and downstream confirmation can be attempted.

**Purpose**
- Signal successful payment completion
- Trigger asynchronous reservation-state validation
- Allow downstream confirmation or refund handling

**Representative payload**
```json
{
  "eventType": "reservationPaymentConfirmed",
  "reservationId": "uuid",
  "paymentId": "stripe-payment-id",
  "occurredAt": "2026-03-16T18:30:00Z"
}
```

---

## Refund Handling

The Payment Service is also the component responsible for executing refunds when payment completion and reservation state become inconsistent.

A representative example is the following:
- a payment confirmation event is processed
- the downstream validator discovers that the reservation is already `CANCELLED`
- the reservation must not transition to `CONFIRMED`
- the system proceeds with a refund instead

In this model, refund execution belongs to the Payment Service, while the decision that a refund is necessary may emerge from downstream business validation.

This keeps payment-provider interactions centralized in one service while still allowing business-state validation to remain externalized.

---

## Summary

The Payment Service is a focused payment orchestration component.

It handles payment execution and publishes payment outcomes, but it does not directly finalize reservation state. Final business decisions are deferred to downstream asynchronous processing, where the latest reservation state is revalidated before confirmation or refund.