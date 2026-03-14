package com.hotel.crs.infra;

import org.jooq.DSLContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;
import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static com.hotel.crs.sql.tables.AvailableRoomNight.AVAILABLE_ROOM_NIGHT;

@SpringBootTest
@Testcontainers
public abstract class FullDatabaseSetup {
    @Autowired protected DSLContext dsl;
    @Autowired protected DynamoDbClient dynamoDbClient;
    @Value("${dynamodb.table-name}") protected String dynamoDbTableName;

    private static final int MYSQL_PORT = 3306;
    private static final int DYNAMODB_PORT = 8000;

    @Container
    static final ComposeContainer COMPOSE_CONTAINER =
            new ComposeContainer(
                    DockerImageName.parse("docker:25.0.5"),
                    new File("docker-compose.yaml")
            )
                    .withExposedService(
                            "mysql-1",
                            MYSQL_PORT,
                            Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(60))
                    )
                    .withExposedService(
                            "dynamodb-1",
                            DYNAMODB_PORT,
                            Wait.forListeningPort().withStartupTimeout(Duration.ofSeconds(60))
                    );

    @DynamicPropertySource
    static void dynamicProperties(DynamicPropertyRegistry registry) {
        Startables.deepStart(COMPOSE_CONTAINER);

        registry.add(
                "spring.datasource.url",
                () -> "jdbc:mysql://"
                        + COMPOSE_CONTAINER.getServiceHost("mysql-1", MYSQL_PORT)
                        + ":"
                        + COMPOSE_CONTAINER.getServicePort("mysql-1", MYSQL_PORT)
        );

        registry.add(
                "dynamodb.endpoint",
                () -> "http://"
                        + COMPOSE_CONTAINER.getServiceHost("dynamodb-1", DYNAMODB_PORT)
                        + ":"
                        + COMPOSE_CONTAINER.getServicePort("dynamodb-1", DYNAMODB_PORT)
        );
    }


    protected void cleanMySql() {
        dsl.deleteFrom(AVAILABLE_ROOM_NIGHT).execute();
    }

    protected void cleanDynamoDb(DynamoDbClient dynamoDbClient) {
        // scan + batch delete or recreate test table contents
        Map<String, AttributeValue> lastEvaluatedKey = null;

        do {
            ScanRequest.Builder scanBuilder = ScanRequest.builder().tableName(dynamoDbTableName);

            if (lastEvaluatedKey != null && !lastEvaluatedKey.isEmpty()) {
                scanBuilder.exclusiveStartKey(lastEvaluatedKey);
            }

            ScanResponse scanResponse = dynamoDbClient.scan(scanBuilder.build());

            batchDelete(scanResponse.items(), dynamoDbClient);

            lastEvaluatedKey = scanResponse.lastEvaluatedKey();
        } while (lastEvaluatedKey != null && !lastEvaluatedKey.isEmpty());
    }


    private void batchDelete(List<Map<String, AttributeValue>> items, DynamoDbClient dynamoDbClient) {
        if (items == null || items.isEmpty()) return;

        List<WriteRequest> deletes = items.stream()
                .map(item -> WriteRequest.builder()
                        .deleteRequest(DeleteRequest.builder()
                                .key(Map.of(
                                        "PK", item.get("PK"),
                                        "SK", item.get("SK")
                                ))
                                .build())
                        .build())
                .toList();

        int maxTransactWriteItemDynamoDbLimit = 25;
        for (int i = 0; i < deletes.size(); i += maxTransactWriteItemDynamoDbLimit) {
            List<WriteRequest> batch = new ArrayList<>(
                    deletes.subList(i, Math.min(i + maxTransactWriteItemDynamoDbLimit, deletes.size()))
            );

            dynamoDbClient.batchWriteItem(BatchWriteItemRequest.builder()
                    .requestItems(Map.of(dynamoDbTableName, batch))
                    .build());
        }
    }
}
