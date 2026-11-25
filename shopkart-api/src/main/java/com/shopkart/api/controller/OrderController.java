package com.shopkart.api.controller;

import com.shopkart.api.config.OpenApiConfig;
import com.shopkart.api.dto.common.PageResponse;
import com.shopkart.api.dto.order.CreateOrderRequest;
import com.shopkart.api.dto.order.OrderResponse;
import com.shopkart.api.dto.order.UpdateOrderStatusRequest;
import com.shopkart.api.service.OrderService;
import com.shopkart.api.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/** All endpoints need a JWT. The caller comes from the token via @AuthenticationPrincipal. */
@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Orders", description = "Place and track orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Place an order for the current user")
    public ResponseEntity<OrderResponse> place(@AuthenticationPrincipal UserDetails user,
                                               @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse order = orderService.placeOrder(user.getUsername(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(order.id())
                .toUri();
        return ResponseEntity.created(location).body(order);
    }

    @GetMapping
    @Operation(summary = "List the current user's orders (newest first)")
    public PageResponse<OrderResponse> myOrders(
            @AuthenticationPrincipal UserDetails user,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return orderService.findOrdersOf(user.getUsername(), pageable);
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List all orders (ADMIN)")
    public PageResponse<OrderResponse> allOrders(
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return orderService.findAll(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one order (owner or ADMIN)")
    public OrderResponse get(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        return orderService.getOrder(id, user.getUsername(), SecurityUtils.isAdmin(user));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a PLACED order and return its stock (owner or ADMIN)")
    public OrderResponse cancel(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        return orderService.cancelOrder(id, user.getUsername(), SecurityUtils.isAdmin(user));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Move an order to SHIPPED or DELIVERED (ADMIN)")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateOrderStatusRequest request) {
        return orderService.updateStatus(id, request.status());
    }
}
