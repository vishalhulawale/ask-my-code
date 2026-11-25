package com.shopkart.api.util;

import com.shopkart.api.dto.order.OrderItemResponse;
import com.shopkart.api.dto.order.OrderResponse;
import com.shopkart.api.dto.product.ProductResponse;
import com.shopkart.api.entity.Order;
import com.shopkart.api.entity.OrderItem;
import com.shopkart.api.entity.Product;

/**
 * Entity -> DTO mapping. Must be called inside a transaction, because Order.items and
 * OrderItem.product are lazily loaded (spring.jpa.open-in-view is false).
 */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static ProductResponse toProductResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getStockQuantity(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }

    public static OrderResponse toOrderResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getOwner().getUsername(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getItems().stream().map(DtoMapper::toOrderItemResponse).toList());
    }

    public static OrderItemResponse toOrderItemResponse(OrderItem item) {
        Product product = item.getProduct();
        return new OrderItemResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getLineTotal());
    }
}
