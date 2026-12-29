package io.github.baobaoit.baofintech;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ApplicationSmokeTest {

    @Autowired
    JdbcClient jdbc;

    @Test
    void startsAndConnectsToPostgres() {
        String version = jdbc.sql("SELECT version()").query(String.class).single();

        assertThat(version).startsWith("PostgreSQL 18");
    }
}
