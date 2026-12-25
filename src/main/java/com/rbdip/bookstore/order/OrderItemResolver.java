package com.rbdip.bookstore.order;

import com.rbdip.bookstore.product.Product;
import com.rbdip.bookstore.product.ProductRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderItemResolver {

    private final ProductRepository productRepository;
    private final OrderValidator validator;

    OrderItemResolver(ProductRepository productRepository, OrderValidator validator) {
        this.productRepository = productRepository;
        this.validator = validator;
    }

    List<ResolvedItem> resolve(List<CreateOrderRequest.Item> items) {
        return items.stream().map(this::resolveItem).toList();
    }

    private ResolvedItem resolveItem(CreateOrderRequest.Item item) {
        Product product = productRepository.findById(item.productId())
                .orElseThrow(() -> new IllegalArgumentException("product " + item.productId() + " not found"));
        int quantity = item.quantity() == null ? 1 : item.quantity();
        validator.validateQuantity(quantity);
        return new ResolvedItem(product, quantity);
    }
}
