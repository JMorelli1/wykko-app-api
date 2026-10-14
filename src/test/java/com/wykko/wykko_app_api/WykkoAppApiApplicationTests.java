package com.wykko.wykko_app_api;

import java.sql.SQLException;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class WykkoAppApiApplicationTests {

	@Autowired
	private DataSource dataSource;

	@Test
	void contextLoadsWithPostgres() throws SQLException {
		try (var connection = dataSource.getConnection();
			var statement = connection.createStatement();
			var result = statement.executeQuery("SELECT 1")) {
			assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
			assertThat(result.next()).isTrue();
			assertThat(result.getInt(1)).isEqualTo(1);
		}
	}

}
