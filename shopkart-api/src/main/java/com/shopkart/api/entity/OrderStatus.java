package com.shopkart.api.entity;

/**
 * Order lifecycle:
 *
 *   PLACED ──► SHIPPED ──► DELIVERED
 *     │
 *     └──► CANCELLED   (stock is returned to inventory)
 */
public enum OrderStatus {
    PLACED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PLACED -> target == SHIPPED || target == CANCELLED;
            case SHIPPED -> target == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
