CREATE TABLE available_room_night (
    hotel_id CHAR(36),
    room_type VARCHAR(50),
    available_date DATE,
    available_count INT NOT NULL,
    price BIGINT NOT NULL,
    PRIMARY KEY (hotel_id, room_type, available_date)
);

CREATE TABLE processed_event (
    projection_key VARCHAR(255) PRIMARY KEY,
    event_id CHAR(36),
    event_type VARCHAR(200),
    processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO available_room_night VALUES ('f165fd03-862b-47d3-bb67-e40b15b006af', 'STANDARD', '2025-04-01', 5, 1000);