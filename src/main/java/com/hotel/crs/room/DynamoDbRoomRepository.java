package com.hotel.crs.room;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Repository
public class DynamoDbRoomRepository implements RoomRepository {
    private static final Logger LOGGER = LoggerFactory.getLogger(DynamoDbRoomRepository.class.getName());
    private final DynamoDbClient dynamoDbClient;
    private final String tableName;
    private final DateTimeFormatter dateFormat;

    public DynamoDbRoomRepository(DynamoDbClient dynamoDbClient, @Value("${dynamodb.table-name}") String tableName) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
        dateFormat = DateTimeFormatter.ISO_LOCAL_DATE;
    }

    @Override
    public void createRoom(Room room) {
        Map<String, AttributeValue> item = new HashMap<>();

        // Keys: HOTEL#id#ROOM#type | METADATA
        item.put("PK", AttributeValue.fromS("HOTEL#" + room.hotelId() + "#ROOM#" + room.type()));
        item.put("SK", AttributeValue.fromS("METADATA"));
        item.put("base_price", AttributeValue.fromN(String.valueOf(room.basePrice())));
        item.put("capacity", AttributeValue.fromN(String.valueOf(room.capacity())));

        putToDynamo(item);
    }

    @Override
    public void createRoomInventory(Room room, LocalDate date, int totalInventory, int availableInventory) {
        Map<String, AttributeValue> item = new HashMap<>();

        String dateStr = dateFormat.format(date);

        // Keys: HOTEL#id#ROOM#type | DATE#date
        item.put("PK", AttributeValue.fromS("HOTEL#" + room.hotelId() + "#ROOM#" + room.type()));
        item.put("SK", AttributeValue.fromS("DATE#" + dateStr));
        item.put("available_inventory", AttributeValue.fromN(String.valueOf(availableInventory)));
        item.put("total_inventory", AttributeValue.fromN(String.valueOf(totalInventory)));
        item.put("final_price", AttributeValue.fromN(String.valueOf(room.basePrice()))); //TODO: What if a Price Override already exists ?

        putToDynamo(item);
    }

    @Override
    public Optional<Integer> getRoomAvailableInventory(UUID hotelId, RoomType roomType, LocalDate date) {
        String pk = String.format("HOTEL#%s#ROOM#%s", hotelId, roomType.name());
        String sk = "DATE#" + dateFormat.format(date);
        Map<String, AttributeValue> keys = Map.of(
                "PK", AttributeValue.fromS(pk),
                "SK", AttributeValue.fromS(sk)
        );

        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(keys)
                .consistentRead(true)
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);
        if (!response.hasItem() || response.item().isEmpty()) return Optional.empty();
        AttributeValue availableInventory = response.item().get("available_inventory");
        if (availableInventory == null) return Optional.empty();

        return Optional.of(Integer.parseInt(availableInventory.n()));
    }





    // ************************** HELPERS **************************

    private void putToDynamo(Map<String, AttributeValue> item) {
        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableName)
                .item(item)
                .build();

        dynamoDbClient.putItem(request);
    }
}
