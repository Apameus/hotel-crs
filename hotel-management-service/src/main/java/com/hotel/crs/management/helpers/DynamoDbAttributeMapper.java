package com.hotel.crs.management.helpers;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import java.util.Map;

public final class DynamoDbAttributeMapper {

    public static String stringFromAttribute(Map<String, AttributeValue> item, String name) {
        AttributeValue av = item.get(name);
        if (av == null || av.s() == null || av.s().isBlank()) {
            throw new IllegalStateException("Missing/blank required attribute: " + name);
        }
        return av.s();
    }

    public static long longFromAttribute(Map<String, AttributeValue> item, String name) {
        AttributeValue av = item.get(name);
        if (av == null || av.n() == null || av.n().isBlank())
            throw new IllegalStateException("Missing/blank required attribute: " + name);
        return Long.parseLong(av.n());
    }
}
