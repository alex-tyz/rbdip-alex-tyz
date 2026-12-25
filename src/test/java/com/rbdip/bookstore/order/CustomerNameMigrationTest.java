package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = "spring.flyway.target=3")
class CustomerNameMigrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        // Подготовленные запросы должны пережить удаление full_name на том же соединении.
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl() + "&prepareThreshold=1");
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);

        Flyway oldSchema = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .target("2")
                .load();
        oldSchema.migrate();
        new JdbcTemplate(oldSchema.getConfiguration().getDataSource()).update("""
                INSERT INTO customers (full_name, address)
                VALUES ('Анна Иванова', 'A'), ('Лев', 'B'), ('Иван Петров Сергеевич', 'C'),
                       ('  Анна  Смирнова ', 'D')
                """);
    }

    @Autowired
    private TestRestTemplate http;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private Flyway flyway;

    @Test
    @Timeout(60)
    void servesRequestsDuringBackfillAndContract() throws Exception {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        http.getRestTemplate().setRequestFactory(factory);
        jdbc.update("INSERT INTO products (name, price) VALUES ('Book', 40)");

        // Запись от старой версии сервиса после expand.
        jdbc.update("INSERT INTO customers (full_name, address) VALUES ('Maria Silva', 'E')");
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers WHERE address = 'E'", String.class))
                .isEqualTo("Silva");
        createOrder("John Smith");
        assertThat(jdbc.queryForObject("SELECT full_name FROM customers WHERE address = 'API'", String.class))
                .isEqualTo("John Smith");

        var active = new AtomicBoolean(true);
        var started = new CountDownLatch(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var reader = pool.submit(() -> {
                int reads = 0;
                while (active.get()) {
                    checkOrders();
                    reads++;
                    if (reads == 1) {
                        started.countDown();
                    }
                }
                return reads;
            });
            var writer = pool.submit(() -> {
                int writes = 0;
                while (active.get()) {
                    createOrder("John Smith");
                    writes++;
                    if (writes == 1) {
                        started.countDown();
                    }
                    Thread.sleep(25);
                }
                return writes;
            });
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                migrateTo("4");
                checkBackfill();
                migrateTo("5");
            } finally {
                active.set(false);
            }
            assertThat(reader.get()).isPositive();
            assertThat(writer.get()).isPositive();
        }
        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns WHERE table_name = 'customers'
                """, String.class)).contains("first_name", "last_name").doesNotContain("full_name");
        createOrder("Лев");
        checkOrders();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers WHERE address = 'API'", Integer.class))
                .isEqualTo(2);
    }

    private void migrateTo(String version) {
        Flyway.configure().dataSource(dataSource)
                .locations(flyway.getConfiguration().getLocations())
                .target(version).load().migrate();
    }

    private void checkBackfill() {
        assertThat(jdbc.queryForList("""
                SELECT last_name FROM customers WHERE address IN ('A', 'B', 'C') ORDER BY address
                """, String.class)).containsExactly("Иванова", "", "Петров Сергеевич");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM customers
                WHERE full_name IS DISTINCT FROM concat_ws(' ', first_name, NULLIF(last_name, ''))
                """, Integer.class)).isZero();
    }

    private void createOrder(String name) {
        var request = new CreateOrderRequest(name, "API", null, "regular", null,
                List.of(new CreateOrderRequest.Item(1L, 1)));
        ResponseEntity<Map> response = http.postForEntity("/orders", request, Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private void checkOrders() {
        ResponseEntity<List> response = http.getForEntity("/orders", List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotEmpty();
        for (Object row : response.getBody()) {
            Map<?, ?> order = (Map<?, ?>) row;
            assertThat(order.get("customerFullName")).isIn("John Smith", "Лев");
        }
    }
}
