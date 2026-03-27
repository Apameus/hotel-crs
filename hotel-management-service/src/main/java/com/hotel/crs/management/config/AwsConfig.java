package com.hotel.crs.management.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.net.URI;

@Configuration
public class AwsConfig {

    @Bean
    public DynamoDbClient dynamoDbClient(@Value("${aws.endpoint}") String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return DynamoDbClient.create();
        }
        return DynamoDbClient.builder()
                .endpointOverride(URI.create(endpoint))
                .build();
    }

    @Bean
    public SqsClient sqsClient(@Value("${aws.endpoint}") String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return SqsClient.create();
        }
        return SqsClient.builder()
                .endpointOverride(URI.create(endpoint))
                .build();
    }
}