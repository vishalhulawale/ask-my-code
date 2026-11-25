package com.shopkart.api.repository;

import com.shopkart.api.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    /** Orders of one customer. Traverses Order.owner.username. */
    Page<Order> findByOwnerUsername(String username, Pageable pageable);

    /**
     * Loads an order with its owner, items and products in one query,
     * avoiding the N+1 select problem for single-order views.
     */
    @EntityGraph(attributePaths = {"owner", "items", "items.product"})
    Optional<Order> findWithItemsById(Long id);
}
