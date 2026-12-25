package com.rbdip.bookstore.order;

import com.rbdip.bookstore.review.PurchaseLookup;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long>, PurchaseLookup {

    @EntityGraph(attributePaths = "product")
    @Query("select item from OrderItem item where item.order.id = :orderId")
    List<OrderItem> findByOrderId(@Param("orderId") Long orderId);

    @Override
    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM order_items item
                JOIN orders o ON o.id = item.order_id
                JOIN customers c ON c.id = o.customer_id
                JOIN split_customer_name(:authorName) n
                    ON n.first_name = c.first_name AND n.last_name = c.last_name
                WHERE item.product_id = :productId
            )
            """, nativeQuery = true)
    boolean hasMatchingPurchase(@Param("productId") Long productId, @Param("authorName") String authorName);
}
