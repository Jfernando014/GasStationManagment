package com.edu.unicauca.gasstation.backend.testsupport;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

/**
 * The PostgreSQL container shared by the tests of a JVM, with one database per kind of test. It starts the first time
 * a database is asked for and no test class stops it: a Spring context that stays cached after its class finished can
 * still reach its database. Testcontainers removes the container when the JVM ends.
 */
public final class SharedPostgres {

    private static final PostgreSQLContainer<?> CONTAINER = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final Set<String> DATABASES = new HashSet<>();

    private SharedPostgres() {
    }

    /** Points the datasource of a test context at a database of the container, creating it the first time. */
    public static void useDatabase(DynamicPropertyRegistry registry, String database) {
        create(database);
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://%s:%d/%s"
                .formatted(CONTAINER.getHost(), CONTAINER.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), database));
        registry.add("spring.datasource.username", CONTAINER::getUsername);
        registry.add("spring.datasource.password", CONTAINER::getPassword);
    }

    private static synchronized void create(String database) {
        CONTAINER.start(); // does nothing if it is already running
        if (DATABASES.contains(database)) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(CONTAINER.getJdbcUrl(), CONTAINER.getUsername(),
                CONTAINER.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE " + database);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the test database " + database, e);
        }
        DATABASES.add(database);
    }
}
