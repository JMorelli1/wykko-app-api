package com.wykko.wykko_app_api;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Arrays;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgresContainer() {
    return new PostgreSQLContainer("postgres:17-alpine")
        .withInitScripts(Arrays.asList(
            "01-schema.sql",
            "02-data.sql",
            "03-sessions.sql",
            "04-event-entries.sql",
            "05-scores.sql",
            "06-event-results.sql"
        ));
  }
}
