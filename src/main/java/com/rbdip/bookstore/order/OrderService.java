package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderValidator validator;
    private final OrderItemResolver itemResolver;
    private final PricingCalculator pricingCalculator;
    private final OrderWriter orderWriter;
    private final OrderConfirmationSender confirmationSender;

    OrderService(
            OrderValidator validator,
            OrderItemResolver itemResolver,
            PricingCalculator pricingCalculator,
            OrderWriter orderWriter,
            OrderConfirmationSender confirmationSender) {
        this.validator = validator;
        this.itemResolver = itemResolver;
        this.pricingCalculator = pricingCalculator;
        this.orderWriter = orderWriter;
        this.confirmationSender = confirmationSender;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        validator.validate(request);
        List<ResolvedItem> items = itemResolver.resolve(request.items());

        List<PricingCalculator.LineItem> lines = items.stream().map(ResolvedItem::toLineItem).toList();
        BigDecimal total = pricingCalculator.calculateOrderTotal(lines, request.customerType(), request.couponCode());

        Order order = orderWriter.save(request, items);
        confirmationSender.send(order, total);
        return order;
    }
}
