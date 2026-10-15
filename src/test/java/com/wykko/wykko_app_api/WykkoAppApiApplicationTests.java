package com.wykko.wykko_app_api;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class WykkoAppApiApplicationTests {
  private Connection connection;

  @Autowired
  private DataSource dataSource;

  @BeforeEach
  void beforeEach() throws SQLException {
    connection = dataSource.getConnection();
  }

  @Test
  void contextLoadsWithPostgres() throws SQLException {
    var statement = connection.createStatement();
    var result = statement.executeQuery("SELECT 1");

    assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
    assertThat(result.next()).isTrue();
    assertThat(result.getInt(1)).isEqualTo(1);
  }

  @Test
  void sampleUsersLoad() throws SQLException {
    var statement = connection.createStatement();
    var result = statement.executeQuery("SELECT Count(*) FROM users");

    assertThat(result.next()).isTrue();
    assertThat(result.getInt(1)).isEqualTo(5);
  }
}
