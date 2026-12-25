package com.rbdip.bookstore.order;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderWriter {

    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;

    OrderWriter(CustomerRepository customerRepository, OrderRepository orderRepository) {
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
    }

    Order save(CreateOrderRequest request, List<ResolvedItem> items) {
        String fullName = request.customerFullName();
        String address = request.customerAddress();
        String phone = request.customerPhone();
        customerRepository.insertIfAbsent(fullName, address, phone);
        Customer customer = customerRepository.findByContactDetails(fullName, address, phone);
        Order order = new Order(customer, "new");

        for (ResolvedItem item : items) {
            order.addItem(item.product(), item.quantity());
        }
        return orderRepository.save(order);
    }
}
