package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class OrderNormalizationTest {

    @Container
    private final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareLegacyOrders() {
        Flyway initial = migrationTo("1");
        initial.migrate();
        jdbc = new JdbcTemplate(initial.getConfiguration().getDataSource());
        jdbc.update("""
                INSERT INTO orders (customer_full_name, customer_address, customer_phone)
                VALUES ('Anna', 'Main Street', NULL), ('Anna', 'Main Street', NULL), ('Anna', 'Park Street', NULL)
                """);
        jdbc.update("""
                INSERT INTO order_items (order_id, product_name, product_price, quantity)
                VALUES (1, 'Refactoring', 40.00, 2)
                """);
    }

    @Test
    void linksExistingOrdersAndReusesCustomersWithIdenticalContactDetails() {
        jdbc.update("INSERT INTO products (name, price) VALUES ('Refactoring', 35.00), ('Refactoring', 40.00)");

        migrationTo("2").migrate();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForList("""
                SELECT c.address FROM orders o JOIN customers c ON c.id = o.customer_id ORDER BY o.id
                """, String.class)).containsExactly("Main Street", "Main Street", "Park Street");
        assertThat(jdbc.queryForList("""
                SELECT product_id FROM order_items WHERE order_id = 1 AND quantity = 2
                """, Long.class)).containsExactly(2L);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void rollsBackWhenProductCannotBeIdentified(int matches) {
        jdbc.update("INSERT INTO products (name, price) SELECT 'Refactoring', 40.00 FROM generate_series(1, ?)",
                matches);

        assertThatThrownBy(() -> migrationTo("2").migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("Cannot resolve product for order_items.id=1");
        assertThat(jdbc.queryForObject("SELECT product_name FROM order_items", String.class))
                .isEqualTo("Refactoring");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders WHERE customer_full_name = 'Anna'", Integer.class))
                .isEqualTo(3);
    }

    private Flyway migrationTo(String version) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .target(version)
                .load();
    }
}
