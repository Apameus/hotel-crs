package com.hotel.crs.room;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
public final class RoomPricingService {

    //todo: add PriceOverride functionality

    public long fetchTotalCostOfReservation(UUID hotelId, RoomType roomType, LocalDate checkIn, LocalDate checkOut){
        return 0; //todo
    }


//    private long fetchTotalPrice(String inventoryPK, List<LocalDate> nights) {
//        List<Map<String, AttributeValue>> keys = nights.stream()
//                .map(date -> Map.of(
//                        "PK", AttributeValue.fromS(inventoryPK),
//                        "SK", AttributeValue.fromS("DATE#" + date)
//                ))
//                .toList();
//
//        KeysAndAttributes keyAttributes = KeysAndAttributes.builder()
//                .keys(keys)
//                .build();
//
//        BatchGetItemResponse response = dynamoDbClient.batchGetItem(batch -> batch.requestItems(Map.of(tableName, keyAttributes)));
//
//        List<Map<String, AttributeValue>> resultPairs = response.responses().getOrDefault(tableName, Collections.emptyList());
//        Map<String, Map<String, AttributeValue>> resultsBySK = resultPairs.stream().collect(Collectors.toMap(
//                m -> m.get("SK").s(),
//                Function.identity(),
//                (a, b) -> b
//
//        ));
//
//        long totalPrice = 0;
//
//        for (LocalDate night : nights) {
//            Map<String, AttributeValue> item = resultsBySK.get("DATE#" + night);
//            if (item == null || !item.containsKey("final_price"))
//                throw new ReservationConflictException("Room inventory or pricing is missing for date: %s".formatted(night), reservation);
//            AttributeValue priceAttribute = item.get("final_price");
//            long datePrice = Long.parseLong(priceAttribute.n());
//            totalPrice += datePrice;
//        }
//        return totalPrice;
//    }


}
