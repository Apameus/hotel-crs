package com.hotel.crs.management.reservation;

import com.hotel.crs.management.NotFoundException;
import com.hotel.crs.management.room.RoomType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static com.hotel.crs.management.helpers.DynamoDbAttributeMapper.longFromAttribute;
import static com.hotel.crs.management.helpers.DynamoDbAttributeMapper.stringFromAttribute;

@Repository
public class DynamoDbReservationRepository implements ReservationRepository {
    private static final Logger LOGGER = LoggerFactory.getLogger(DynamoDbReservationRepository.class.getName());
    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    public DynamoDbReservationRepository(DynamoDbClient dynamoDbClient, @Value("${aws.dynamodb.table-name}") String tableName) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
    }

    @Override
    public void createReservation(Reservation reservation, String idempotencyKey) throws ReservationConflictException {
        List<LocalDate> nights = reservation.checkIn().datesUntil(reservation.checkOut()).toList();
        List<TransactWriteItem> writes = decrementRoomInventory(reservation, nights);

        Put putReservation = createPutReservation(reservation);
        writes.add(TransactWriteItem.builder().put(putReservation).build());

        Update updateIdempotencyStatus = createUpdateIdempotencyStatus(idempotencyKey);
        writes.add(TransactWriteItem.builder().update(updateIdempotencyStatus).build());
        try {
            dynamoDbClient.transactWriteItems(req -> req.transactItems(writes));
        } catch (TransactionCanceledException e) {
            LOGGER.warn("Failed to create reservation with id {}", reservation.reservationId(), e);
            throw new ReservationConflictException("Failed to create reservation", reservation);
        }
    }

    @Override
    public void cancelReservation(Reservation reservation) throws NotFoundException {
        List<TransactWriteItem> writes = new ArrayList<>();
        Update updateReservationStatus = cancelReservationStatus(reservation.reservationId());
        writes.add(TransactWriteItem.builder().update(updateReservationStatus).build());

        reservation.checkIn()
                .datesUntil(reservation.checkOut())
                .forEach(night -> {
                    String sk = "DATE#" + night;
                    writes.add(createIncrementInventory(reservation, sk));
                });

        try {
            dynamoDbClient.transactWriteItems(req -> req.transactItems(writes).build());
        } catch (TransactionCanceledException e) {
            LOGGER.warn("Cancellation of reservation with id {} failed", reservation.reservationId(), e);
        }
    }

    @Override
    public Optional<Reservation> getReservationById(UUID reservationId) {
        Map<String, AttributeValue> keys = Map.of(
                "PK", AttributeValue.fromS("RESERVATION#" + reservationId),
                "SK", AttributeValue.fromS("METADATA")
        );

        GetItemRequest request = GetItemRequest.builder()
                .key(keys)
                .tableName(tableName)
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);
        if (!response.hasItem() || response.item().isEmpty()) return Optional.empty();
        Map<String, AttributeValue> item = response.item();
        return Optional.of(mapReservation(item, reservationId));
    }

    @Override
    public Optional<Reservation> getReservationByIdempotencyKey(String idempotencyKey) {
        Map<String, AttributeValue> keys = Map.of(
                "PK", AttributeValue.fromS("IDEMPOTENCY#" + idempotencyKey),
                "SK", AttributeValue.fromS("CREATE_RESERVATION")
        );

        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(keys)
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);
        if (!response.hasItem() || response.item().isEmpty()) return Optional.empty();

        String reservationIdStr = stringFromAttribute(response.item(), "reservation_id");
        UUID reservationID = UUID.fromString(reservationIdStr);

        return getReservationById(reservationID);
    }

    @Override
    public void updateReservationStatus(UUID reservationId, ReservationStatus newStatus, ReservationStatus expectedStatus) throws ReservationStatusException {
        Map<String, AttributeValue> reservationKeys = Map.of(
                "PK", AttributeValue.fromS("RESERVATION#" + reservationId),
                "SK", AttributeValue.fromS("METADATA")
        );

        UpdateItemRequest update = UpdateItemRequest.builder()
                .tableName(tableName)
                .key(reservationKeys)
                .updateExpression("SET #status = :status")
                .conditionExpression("attribute_exists(PK) AND (#status = :expectedStatus OR #status = :expectedStatus)")
                .expressionAttributeNames(Map.of("#status","status"))
                .expressionAttributeValues(Map.of(
                        ":status", AttributeValue.fromS(newStatus.toString()),
                        ":expectedStatus", AttributeValue.fromS(expectedStatus.toString())))
                .build();
        try {
            dynamoDbClient.updateItem(update);
        } catch (ConditionalCheckFailedException e) {
            LOGGER.warn("Failed to update reservation with id {}", reservationId, e);
            throw new ReservationStatusException("Failed to update reservation with id (%s) to new status (%s)".formatted(reservationId,  newStatus));
        }
    }

    public void claimIdempotencyKey(String idempotencyKey, UUID reservationId, Instant expiration) throws IdempotentOperationException {
        PutItemRequest put = PutItemRequest.builder()
                .tableName(tableName)
                .item(Map.of(
                        "PK", AttributeValue.fromS("IDEMPOTENCY#" + idempotencyKey),
                        "SK", AttributeValue.fromS("CREATE_RESERVATION"),
                        "status", AttributeValue.fromS(IdempotencyStatus.IN_PROGRESS.name()),
                        "reservation_id", AttributeValue.fromS(reservationId.toString()),
                        "created_at", AttributeValue.fromS(Instant.now().toString()),
                        "ttl", AttributeValue.fromN(Long.toString(expiration.getEpochSecond())))
                )
                .conditionExpression("attribute_not_exists(PK)")
                .build();

        try {
            LOGGER.trace("Claiming idempotency key {}", idempotencyKey);
            dynamoDbClient.putItem(put);
        } catch (ConditionalCheckFailedException e) {
            LOGGER.warn("Failed to claim idempotency key {}", idempotencyKey, e);
            throw new IdempotentOperationException("Failed to claim idempotency key " + idempotencyKey);
        }
    }

    @Override
    public Optional<IdempotencyStatus> getIdempotencyStatus(String idempotencyKey) {
        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(Map.of(
                        "PK", AttributeValue.fromS("IDEMPOTENCY#" + idempotencyKey),
                        "SK", AttributeValue.fromS("CREATE_RESERVATION")))
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);
        if (!response.hasItem() || response.item().isEmpty()) return Optional.empty();

        String idempotencyStatusStr = stringFromAttribute(response.item(), "status");
        IdempotencyStatus idempotencyStatus = IdempotencyStatus.valueOf(idempotencyStatusStr);

        return Optional.of(idempotencyStatus);
    }


    // *********************************** HELPERS ***************************************
    private String getInventoryPK(UUID hotelId, RoomType roomType) {
        return "HOTEL#" + hotelId + "#ROOM#" + roomType;
    }

    private Update createUpdateIdempotencyStatus(String idempotencyKey) {
        Update update = Update.builder()
                .tableName(tableName)
                .key(Map.of("PK", AttributeValue.fromS("IDEMPOTENCY#" + idempotencyKey),
                        "SK", AttributeValue.fromS("CREATE_RESERVATION")))
                .updateExpression("SET #status = :completed")
                .conditionExpression("attribute_exists(PK)")
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(Map.of(":completed", AttributeValue.fromS("COMPLETED")))
                .build();

        return update;
    }

    private List<TransactWriteItem> decrementRoomInventory(Reservation reservation, List<LocalDate> nights) {
        String inventoryPK = getInventoryPK(reservation.hotelId(), reservation.roomType());
        List<TransactWriteItem> writes = new ArrayList<>();

        for (LocalDate night : nights) {
            Update update = Update.builder()
                    .tableName(tableName)
                    .key(Map.of(
                            "PK", AttributeValue.fromS(inventoryPK),
                            "SK", AttributeValue.fromS("DATE#" + night)
                    ))
                    .updateExpression("SET available_inventory = available_inventory - :one")
                    .conditionExpression("attribute_exists(PK) AND available_inventory > :zero")
                    .expressionAttributeValues(Map.of(
                            ":one", AttributeValue.fromN("1"),
                            ":zero", AttributeValue.fromN("0")))
                    .build();

            writes.add(TransactWriteItem.builder().update(update).build());
        }
        return writes;
    }

    private TransactWriteItem createIncrementInventory(Reservation reservation, String sk) {
        return TransactWriteItem.builder()
                .update(Update.builder()
                        .tableName(tableName)
                        .key(Map.of(
                                "PK", AttributeValue.fromS(getInventoryPK(reservation.hotelId(), reservation.roomType())),
                                "SK", AttributeValue.fromS(sk)))
                        .updateExpression("SET available_inventory = available_inventory + :one")
                        .conditionExpression("attribute_exists(PK) AND available_inventory < total_inventory")
                        .expressionAttributeValues(Map.of(":one", AttributeValue.fromN("1")))
                        .build())
                .build();
    }

    private Put createPutReservation(Reservation reservation) {
        // Key: RESERVATION#{id} | METADATA
        Map<String, AttributeValue> valuesMap = new HashMap<>();
        valuesMap.put("PK", AttributeValue.fromS("RESERVATION#" + reservation.reservationId()));
        valuesMap.put("SK", AttributeValue.fromS("METADATA"));
        valuesMap.put("hotel_id", AttributeValue.fromS(reservation.hotelId().toString()));
        valuesMap.put("guest_id", AttributeValue.fromS(reservation.guestId().toString()));
        valuesMap.put("room_type", AttributeValue.fromS(reservation.roomType().toString()));
        valuesMap.put("check_in", AttributeValue.fromS(reservation.checkIn().toString()));
        valuesMap.put("check_out", AttributeValue.fromS(reservation.checkOut().toString()));
        valuesMap.put("status", AttributeValue.fromS(reservation.status().toString()));
        valuesMap.put("total_price", AttributeValue.fromN(Long.toString(reservation.totalPrice())));
        valuesMap.put("payment_intent", AttributeValue.fromS(reservation.paymentIntentId()));
        valuesMap.put("payment_expiration", AttributeValue.fromN(Long.toString(reservation.paymentExpiration().getEpochSecond())));

        return Put.builder()
                .tableName(tableName)
                .item(valuesMap)
                .conditionExpression("attribute_not_exists(PK)")
                .build();
    }

    private Update cancelReservationStatus(UUID reservationId) {
        Map<String, AttributeValue> reservationKeys = Map.of(
                "PK", AttributeValue.fromS("RESERVATION#" + reservationId),
                "SK", AttributeValue.fromS("METADATA")
        );

        Update update = Update.builder()
                .tableName(tableName)
                .key(reservationKeys)
                .updateExpression("SET #status = :cancelled")
                .conditionExpression("attribute_exists(PK) AND #status <> :cancelled")
                .expressionAttributeNames(Map.of("#status", "status"))
                .expressionAttributeValues(Map.of(":cancelled", AttributeValue.fromS("CANCELLED")))
                .build();

        return update;
    }

    private Reservation mapReservation(Map<String, AttributeValue> item, UUID reservationId) {
        return new Reservation(
                reservationId,
                UUID.fromString(stringFromAttribute(item, "guest_id")),
                UUID.fromString(stringFromAttribute(item, "hotel_id")),
                RoomType.valueOf(stringFromAttribute(item, "room_type")),
                LocalDate.parse(stringFromAttribute(item, "check_in")),
                LocalDate.parse(stringFromAttribute(item, "check_out")),
                ReservationStatus.valueOf(stringFromAttribute(item, "status")),
                longFromAttribute(item, "total_price"),
                stringFromAttribute(item, "payment_intent"),
                Instant.ofEpochSecond(longFromAttribute(item, "payment_expiration"))
        );
    }


}
