package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO customers (first_name, last_name, address, phone)
            SELECT first_name, last_name, :address, :phone
            FROM split_customer_name(:fullName)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("fullName") String fullName, @Param("address") String address,
            @Param("phone") String phone);

    @Query(value = """
            SELECT c.id, c.first_name, c.last_name, c.address, c.phone
            FROM customers c
            JOIN split_customer_name(:fullName) n
                ON c.first_name = n.first_name AND c.last_name = n.last_name
            WHERE c.address IS NOT DISTINCT FROM :address
              AND c.phone IS NOT DISTINCT FROM :phone
            """, nativeQuery = true)
    Customer findByContactDetails(@Param("fullName") String fullName, @Param("address") String address,
            @Param("phone") String phone);
}
