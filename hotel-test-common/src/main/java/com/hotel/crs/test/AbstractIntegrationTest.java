package com.hotel.crs.test;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;

import java.io.File;

@SpringBootTest
public abstract class AbstractIntegrationTest {

    static final ComposeContainer COMPOSE = new ComposeContainer(new File("../docker-compose.yaml"))
            .withExposedService("localstack", 4566, Wait.forHealthcheck())
            .withExposedService("mysql", 3306, Wait.forHealthcheck());

    static {
        System.setProperty("aws.region", "eu-north-1");
        System.setProperty("aws.accessKeyId", "test");
        System.setProperty("aws.secretKey", "test");
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        COMPOSE.start();

        ContainerState localstack = COMPOSE.getContainerByServiceName("localstack").orElseThrow();
        ContainerState mysql = COMPOSE.getContainerByServiceName("mysql").orElseThrow();

        registry.add("spring.datasource.url",
                () -> "jdbc:mysql://%s:%d/hotel".formatted(mysql.getHost(), mysql.getFirstMappedPort()));
        registry.add("aws.endpoint",
                () -> "http://%s:%d".formatted(localstack.getHost(), localstack.getFirstMappedPort()));
    }


}
