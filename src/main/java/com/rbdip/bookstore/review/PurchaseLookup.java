package com.rbdip.bookstore.review;

/** Поиск совпадения в истории заказов по товару и имени автора. */
public interface PurchaseLookup {

    boolean hasMatchingPurchase(Long productId, String authorName);
}
