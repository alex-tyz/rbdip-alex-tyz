package com.rbdip.bookstore.order;

import com.rbdip.bookstore.product.Product;

record ResolvedItem(Product product, int quantity) {

    PricingCalculator.LineItem toLineItem() {
        return new PricingCalculator.LineItem(product.getPrice(), quantity);
    }
}
