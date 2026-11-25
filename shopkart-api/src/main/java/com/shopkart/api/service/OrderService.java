package com.shopkart.api.service;

import com.shopkart.api.dto.common.PageResponse;
import com.shopkart.api.dto.order.CreateOrderRequest;
import com.shopkart.api.dto.order.OrderItemRequest;
import com.shopkart.api.dto.order.OrderResponse;
import com.shopkart.api.entity.AppUser;
import com.shopkart.api.entity.Order;
import com.shopkart.api.entity.OrderItem;
import com.shopkart.api.entity.OrderStatus;
import com.shopkart.api.entity.Product;
import com.shopkart.api.exception.BusinessRuleException;
import com.shopkart.api.exception.ResourceNotFoundException;
import com.shopkart.api.repository.OrderRepository;
import com.shopkart.api.repository.ProductRepository;
import com.shopkart.api.repository.UserRepository;
import com.shopkart.api.util.DtoMapper;
import com.shopkart.api.util.OrderNumberGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Order placement and lifecycle.
 *
 * Rules:
 *  - Placing an order removes stock immediately; the whole order fails if any item is short.
 *  - Customers see and cancel only their own orders; ADMIN sees and manages all orders.
 *  - Only PLACED orders can be cancelled, and cancelling returns the stock.
 *  - Status changes follow OrderStatus.canTransitionTo().
 */
@Service
@Transactional(readOnly = true)
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository,
                        UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    /**
     * Places an order for the given user. Runs in one transaction: if any line fails
     * (unknown product, not enough stock), no stock is changed and no order is saved.
     */
    @Transactional
    public OrderResponse placeOrder(String username, CreateOrderRequest request) {
        AppUser owner = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", username));

        // The same product may appear twice in the request; merge it into one line.
        Map<Long, Integer> quantityByProduct = request.items().stream()
                .collect(Collectors.toMap(OrderItemRequest::productId, OrderItemRequest::quantity,
                        Integer::sum, LinkedHashMap::new));

        Order order = new Order(OrderNumberGenerator.next(), owner);

        quantityByProduct.forEach((productId, quantity) -> {
            Product product = productRepository.findByIdAndActiveTrue(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product", productId));

            if (product.getStockQuantity() < quantity) {
                throw new BusinessRuleException("Insufficient stock for %s: requested %d, available %d"
                        .formatted(product.getSku(), quantity, product.getStockQuantity()));
            }

            // Product has @Version, so a concurrent order for the same product fails on commit
            // instead of overselling.
            product.decreaseStock(quantity);
            order.addItem(new OrderItem(product, quantity, product.getPrice()));
        });

        Order saved = orderRepository.save(order);
        log.info("Order {} placed by {} for {}", saved.getOrderNumber(), username, saved.getTotalAmount());
        return DtoMapper.toOrderResponse(saved);
    }

    public PageResponse<OrderResponse> findOrdersOf(String username, Pageable pageable) {
        return PageResponse.from(orderRepository.findByOwnerUsername(username, pageable)
                .map(DtoMapper::toOrderResponse));
    }

    public PageResponse<OrderResponse> findAll(Pageable pageable) {
        return PageResponse.from(orderRepository.findAll(pageable).map(DtoMapper::toOrderResponse));
    }

    public OrderResponse getOrder(Long orderId, String username, boolean isAdmin) {
        return DtoMapper.toOrderResponse(loadAccessibleOrder(orderId, username, isAdmin));
    }

    /** Cancels a PLACED order and returns its stock. Allowed for the owner or an ADMIN. */
    @Transactional
    public OrderResponse cancelOrder(Long orderId, String username, boolean isAdmin) {
        Order order = loadAccessibleOrder(orderId, username, isAdmin);
        order.changeStatus(OrderStatus.CANCELLED);
        order.getItems().forEach(item -> item.getProduct().increaseStock(item.getQuantity()));
        log.info("Order {} cancelled by {}", order.getOrderNumber(), username);
        return DtoMapper.toOrderResponse(order);
    }

    /** ADMIN-only status changes such as SHIPPED and DELIVERED. */
    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus) {
        if (newStatus == OrderStatus.CANCELLED) {
            // Cancelling must also restore stock, so it has its own endpoint.
            throw new BusinessRuleException("Use POST /api/orders/{id}/cancel to cancel an order");
        }
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        order.changeStatus(newStatus);
        return DtoMapper.toOrderResponse(order);
    }

    /**
     * Returns the order if the caller may see it. A customer asking for someone else's order gets 404,
     * not 403, so they can't discover which order ids exist.
     */
    private Order loadAccessibleOrder(Long orderId, String username, boolean isAdmin) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        if (!isAdmin && !order.isOwnedBy(username)) {
            throw new ResourceNotFoundException("Order", orderId);
        }
        return order;
    }
}
