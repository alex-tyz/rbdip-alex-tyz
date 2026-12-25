package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import com.rbdip.bookstore.review.PurchaseLookup;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class OrderAndReviewTest extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private PurchaseLookup purchaseLookup;

    @Test
    void loadsOrdersWithAllItemsInOneQuery() {
        Long first = createProduct("First book");
        Long second = createProduct("Second book");
        createOrder(List.of(new CreateOrderRequest.Item(first, 2), new CreateOrderRequest.Item(second, 1)));
        createOrder(List.of(new CreateOrderRequest.Item(first, 3)));

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        ResponseEntity<List> result = restTemplate.getForEntity("/orders", List.class);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(statistics.getPrepareStatementCount()).isOne();
        List<?> orders = result.getBody();
        assertThat(orders).hasSize(2);
        Map<?, ?> firstOrder = (Map<?, ?>) orders.get(0);
        Map<?, ?> secondOrder = (Map<?, ?>) orders.get(1);
        assertThat(firstOrder.get("customerFullName")).isEqualTo("Anna Smith");
        assertThat(firstOrder.get("items")).isEqualTo(List.of(
                Map.of("productName", "First book", "quantity", 2),
                Map.of("productName", "Second book", "quantity", 1)));
        assertThat(secondOrder.get("items")).isEqualTo(List.of(Map.of("productName", "First book", "quantity", 3)));
    }

    @Test
    void matchesOnlyThePurchasedProductAndKeepsReviewsOpenToOtherAuthors() {
        Long purchased = createProduct("Purchased");
        Long other = createProduct("Other");
        createOrder(List.of(new CreateOrderRequest.Item(purchased, 1)));

        assertThat(purchaseLookup.hasMatchingPurchase(purchased, "Anna Smith")).isTrue();
        assertThat(purchaseLookup.hasMatchingPurchase(other, "Anna Smith")).isFalse();
        assertThat(purchaseLookup.hasMatchingPurchase(purchased, "Another Author")).isFalse();

        String path = "/products/" + purchased + "/reviews";
        assertThat(restTemplate.postForEntity(path, Map.of("authorName", "Anna Smith", "rating", 5), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(restTemplate.postForEntity(path, Map.of("rating", 4), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CREATED);
        List<?> reviews = restTemplate.getForObject(path, List.class);
        assertThat(reviews).hasSize(2);
        assertThat(reviews.stream().map(row -> ((Map<?, ?>) row).get("authorName").toString()))
                .containsExactlyInAnyOrder("Anna Smith", "anonymous");
    }

    private Long createProduct(String name) {
        Map<?, ?> product = restTemplate.postForObject("/products", Map.of("name", name, "price", 40), Map.class);
        return Long.valueOf(product.get("id").toString());
    }

    private void createOrder(List<CreateOrderRequest.Item> items) {
        var request = new CreateOrderRequest("Anna Smith", "Main Street", null, "regular", null, items);
        assertThat(restTemplate.postForEntity("/orders", request, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }
}
