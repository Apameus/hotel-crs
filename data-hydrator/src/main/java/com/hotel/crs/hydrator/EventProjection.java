package com.hotel.crs.hydrator;

import com.hotel.crs.management.common.EventType;

import java.time.LocalDateTime;
import java.util.UUID;

public record EventProjection(String projectionKey, UUID eventId, EventType eventType, LocalDateTime processedAt) {
}
