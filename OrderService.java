package com.shopkart.orders;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Logger;

/**
 * Core order-processing service for the ShopKart e-commerce platform.
 *
 * Responsibilities:
 *  - Validates and prices incoming orders (coupons, loyalty tiers, bulk discounts).
 *  - Reserves inventory, then charges the customer with retries on gateway timeouts.
 *  - Holds high-value orders from new customers for manual fraud review.
 *  - Drives the order lifecycle through a strict state machine.
 *  - Guarantees idempotency: the same idempotency key never creates two orders.
 */
public class OrderService {

    private static final Logger log = Logger.getLogger(OrderService.class.getName());

    static final BigDecimal HIGH_VALUE_THRESHOLD = new BigDecimal("50000.00");
    static final int NEW_CUSTOMER_DAYS = 30;
    static final int MAX_PAYMENT_ATTEMPTS = 3;
    static final Duration BASE_BACKOFF = Duration.ofMillis(200);
    static final int MAX_LINE_ITEMS = 50;
    static final int MAX_QUANTITY_PER_ITEM = 100;

    // ------------------------------------------------------------------
    // Domain types
    // ------------------------------------------------------------------

    public enum OrderStatus {
        CREATED, PENDING_REVIEW, PAID, PAYMENT_FAILED, SHIPPED, DELIVERED, CANCELLED, REFUNDED
    }

    public enum LoyaltyTier { NONE, SILVER, GOLD, PLATINUM }

    public record Customer(String id, LoyaltyTier tier, Instant registeredAt) {}

    public record OrderItem(String sku, int quantity, BigDecimal unitPrice) {
        public BigDecimal lineTotal() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity));
        }
    }

    public record Coupon(String code, BigDecimal percentOff, BigDecimal maxDiscount, Instant expiresAt) {}

    public record PriceBreakdown(BigDecimal subtotal,
                                 BigDecimal couponDiscount,
                                 BigDecimal tierDiscount,
                                 BigDecimal bulkDiscount,
                                 BigDecimal total) {}

    public record StatusChange(OrderStatus from, OrderStatus to, Instant at, String reason) {}

    public static class Order {
        private final String id;
        private final Customer customer;
        private final List<OrderItem> items;
        private final String idempotencyKey;
        private OrderStatus status = OrderStatus.CREATED;
        private PriceBreakdown breakdown;
        private String paymentRef;
        private final List<StatusChange> history = new ArrayList<>();

        Order(String id, Customer customer, List<OrderItem> items, String idempotencyKey) {
            this.id = id;
            this.customer = customer;
            this.items = List.copyOf(items);
            this.idempotencyKey = idempotencyKey;
        }

        public String getId() { return id; }
        public Customer getCustomer() { return customer; }
        public List<OrderItem> getItems() { return items; }
        public String getIdempotencyKey() { return idempotencyKey; }
        public OrderStatus getStatus() { return status; }
        public PriceBreakdown getBreakdown() { return breakdown; }
        public String getPaymentRef() { return paymentRef; }
        public List<StatusChange> getHistory() { return Collections.unmodifiableList(history); }
    }

    // ------------------------------------------------------------------
    // Collaborators (implemented elsewhere: REST clients, JPA, Kafka...)
    // ------------------------------------------------------------------

    public interface InventoryClient {
        boolean reserve(String orderId, List<OrderItem> items);
        void release(String orderId);
    }

    public interface PaymentGateway {
        /** Returns a payment reference. Gateway de-duplicates on idempotencyKey. */
        String charge(String customerId, BigDecimal amount, String idempotencyKey) throws PaymentDeclinedException;
        void refund(String paymentRef, BigDecimal amount);
    }

    public interface EventPublisher {
        void publish(String eventType, Order order);
    }

    public interface OrderRepository {
        void save(Order order);
        Optional<Order> findById(String orderId);
    }

    // ------------------------------------------------------------------
    // Exceptions
    // ------------------------------------------------------------------

    public static class OrderValidationException extends RuntimeException {
        public OrderValidationException(String msg) { super(msg); }
    }

    public static class OutOfStockException extends RuntimeException {
        public OutOfStockException(String orderId) { super("Inventory unavailable for order " + orderId); }
    }

    public static class IllegalTransitionException extends RuntimeException {
        public IllegalTransitionException(OrderStatus from, OrderStatus to) {
            super("Cannot move order from " + from + " to " + to);
        }
    }

    /** Card declined, insufficient funds, etc. Never retried. */
    public static class PaymentDeclinedException extends Exception {
        public PaymentDeclinedException(String msg) { super(msg); }
    }

    /** Gateway did not answer in time. Safe to retry because charges are idempotent. */
    public static class PaymentTimeoutException extends RuntimeException {
        public PaymentTimeoutException(String msg) { super(msg); }
    }

    // ------------------------------------------------------------------
    // State machine
    // ------------------------------------------------------------------

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(OrderStatus.CREATED,
                EnumSet.of(OrderStatus.PENDING_REVIEW, OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PENDING_REVIEW,
                EnumSet.of(OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PAID, EnumSet.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.CANCELLED, EnumSet.of(OrderStatus.REFUNDED));
        ALLOWED_TRANSITIONS.put(OrderStatus.SHIPPED, EnumSet.of(OrderStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.PAYMENT_FAILED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.REFUNDED, EnumSet.noneOf(OrderStatus.class));
    }

    // ------------------------------------------------------------------
    // Fields
    // ------------------------------------------------------------------

    private final InventoryClient inventory;
    private final PaymentGateway paymentGateway;
    private final EventPublisher events;
    private final OrderRepository repository;
    private final PricingEngine pricing;
    private final Clock clock;

    /** idempotencyKey -> orderId */
    private final Map<String, String> idempotencyIndex = new ConcurrentHashMap<>();
    /** One lock per order so two threads never mutate the same order at once. */
    private final Map<String, ReentrantLock> orderLocks = new ConcurrentHashMap<>();

    public OrderService(InventoryClient inventory, PaymentGateway paymentGateway, EventPublisher events,
                        OrderRepository repository, Clock clock) {
        this.inventory = inventory;
        this.paymentGateway = paymentGateway;
        this.events = events;
        this.repository = repository;
        this.clock = clock;
        this.pricing = new PricingEngine(clock);
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    public Order placeOrder(Customer customer, List<OrderItem> items, Optional<Coupon> coupon, String idempotencyKey) {
        validate(customer, items, idempotencyKey);

        String orderId = UUID.randomUUID().toString();
        String existingId = idempotencyIndex.putIfAbsent(idempotencyKey, orderId);
        if (existingId != null) {
            log.info(() -> "Duplicate request for key " + idempotencyKey + ", returning order " + existingId);
            return repository.findById(existingId)
                    .orElseThrow(() -> new IllegalStateException("Idempotency index points to missing order " + existingId));
        }

        Order order = new Order(orderId, customer, items, idempotencyKey);
        ReentrantLock lock = lockFor(orderId);
        lock.lock();
        try {
            order.breakdown = pricing.calculate(customer, items, coupon);
            repository.save(order);

            if (!inventory.reserve(orderId, items)) {
                idempotencyIndex.remove(idempotencyKey);
                throw new OutOfStockException(orderId);
            }

            if (requiresManualReview(customer, order.breakdown.total())) {
                transition(order, OrderStatus.PENDING_REVIEW, "High-value order from new customer");
                repository.save(order);
                events.publish("ORDER_HELD_FOR_REVIEW", order);
                return order;
            }

            collectPayment(order);
            repository.save(order);
            return order;
        } finally {
            lock.unlock();
        }
    }

    /** Called by the fraud team after reviewing a held order. */
    public Order approveReview(String orderId) {
        ReentrantLock lock = lockFor(orderId);
        lock.lock();
        try {
            Order order = load(orderId);
            if (order.status != OrderStatus.PENDING_REVIEW) {
                throw new IllegalTransitionException(order.status, OrderStatus.PAID);
            }
            collectPayment(order);
            repository.save(order);
            return order;
        } finally {
            lock.unlock();
        }
    }

    public Order cancelOrder(String orderId, String reason) {
        ReentrantLock lock = lockFor(orderId);
        lock.lock();
        try {
            Order order = load(orderId);
            switch (order.status) {
                case CREATED, PENDING_REVIEW -> {
                    inventory.release(orderId);
                    transition(order, OrderStatus.CANCELLED, reason);
                }
                case PAID -> {
                    inventory.release(orderId);
                    transition(order, OrderStatus.CANCELLED, reason);
                    paymentGateway.refund(order.paymentRef, order.breakdown.total());
                    transition(order, OrderStatus.REFUNDED, "Auto-refund on cancellation");
                    events.publish("ORDER_REFUNDED", order);
                }
                case SHIPPED, DELIVERED -> throw new IllegalTransitionException(order.status, OrderStatus.CANCELLED);
                default -> throw new IllegalTransitionException(order.status, OrderStatus.CANCELLED);
            }
            repository.save(order);
            events.publish("ORDER_CANCELLED", order);
            return order;
        } finally {
            lock.unlock();
        }
    }

    public Order markShipped(String orderId) {
        ReentrantLock lock = lockFor(orderId);
        lock.lock();
        try {
            Order order = load(orderId);
            transition(order, OrderStatus.SHIPPED, "Handed to courier");
            repository.save(order);
            events.publish("ORDER_SHIPPED", order);
            return order;
        } finally {
            lock.unlock();
        }
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private void collectPayment(Order order) {
        try {
            order.paymentRef = chargeWithRetry(order);
            transition(order, OrderStatus.PAID, "Payment captured");
            events.publish("ORDER_PAID", order);
        } catch (PaymentDeclinedException e) {
            inventory.release(order.id);
            transition(order, OrderStatus.PAYMENT_FAILED, e.getMessage());
            events.publish("ORDER_PAYMENT_FAILED", order);
        }
    }

    /**
     * Charges the customer. Timeouts are retried with exponential backoff
     * (200ms, 400ms, ...). Declines are thrown immediately.
     */
    private String chargeWithRetry(Order order) throws PaymentDeclinedException {
        for (int attempt = 1; attempt <= MAX_PAYMENT_ATTEMPTS; attempt++) {
            try {
                return paymentGateway.charge(order.customer.id(), order.breakdown.total(), order.idempotencyKey);
            } catch (PaymentTimeoutException e) {
                if (attempt == MAX_PAYMENT_ATTEMPTS) {
                    throw e;
                }
                long backoffMs = BASE_BACKOFF.toMillis() * (1L << (attempt - 1));
                final int currentAttempt = attempt;
                log.warning(() -> "Payment timeout for order " + order.id + ", attempt " + currentAttempt
                        + ", retrying in " + backoffMs + "ms");
                sleep(backoffMs);
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private boolean requiresManualReview(Customer customer, BigDecimal total) {
        boolean isNewCustomer = customer.registeredAt()
                .isAfter(clock.instant().minus(Duration.ofDays(NEW_CUSTOMER_DAYS)));
        return isNewCustomer && total.compareTo(HIGH_VALUE_THRESHOLD) > 0;
    }

    private void transition(Order order, OrderStatus to, String reason) {
        Set<OrderStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(order.status, Set.of());
        if (!allowed.contains(to)) {
            throw new IllegalTransitionException(order.status, to);
        }
        order.history.add(new StatusChange(order.status, to, clock.instant(), reason));
        order.status = to;
    }

    private void validate(Customer customer, List<OrderItem> items, String idempotencyKey) {
        if (customer == null || customer.id() == null) {
            throw new OrderValidationException("Customer is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new OrderValidationException("Idempotency key is required");
        }
        if (items == null || items.isEmpty()) {
            throw new OrderValidationException("Order must contain at least one item");
        }
        if (items.size() > MAX_LINE_ITEMS) {
            throw new OrderValidationException("Too many line items: " + items.size());
        }
        Set<String> seenSkus = new HashSet<>();
        for (OrderItem item : items) {
            if (!seenSkus.add(item.sku())) {
                throw new OrderValidationException("Duplicate SKU " + item.sku() + "; merge quantities instead");
            }
            if (item.quantity() < 1 || item.quantity() > MAX_QUANTITY_PER_ITEM) {
                throw new OrderValidationException("Invalid quantity for " + item.sku());
            }
            if (item.unitPrice() == null || item.unitPrice().signum() <= 0) {
                throw new OrderValidationException("Invalid price for " + item.sku());
            }
        }
    }

    private Order load(String orderId) {
        return repository.findById(orderId)
                .orElseThrow(() -> new OrderValidationException("Unknown order " + orderId));
    }

    private ReentrantLock lockFor(String orderId) {
        return orderLocks.computeIfAbsent(orderId, id -> new ReentrantLock());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during payment backoff", e);
        }
    }

    // ------------------------------------------------------------------
    // Pricing
    // ------------------------------------------------------------------

    /**
     * Discount rules (agreed with Marketing, see ticket SK-1182):
     *  1. Coupon is applied first, on the subtotal, capped at coupon.maxDiscount.
     *  2. Loyalty tier discount is applied on the post-coupon amount.
     *  3. Bulk discount (3%) applies when total quantity >= 10, also on the post-coupon amount.
     *  4. Combined discount may not exceed 30% of subtotal. If it does, bulk is cut first,
     *     then tier. The coupon is never reduced because the customer was promised it.
     */
    static class PricingEngine {
        private static final BigDecimal MAX_TOTAL_DISCOUNT_RATIO = new BigDecimal("0.30");
        private static final BigDecimal BULK_RATE = new BigDecimal("0.03");
        private static final int BULK_MIN_QUANTITY = 10;
        private static final Map<LoyaltyTier, BigDecimal> TIER_RATES = Map.of(
                LoyaltyTier.NONE, BigDecimal.ZERO,
                LoyaltyTier.SILVER, new BigDecimal("0.02"),
                LoyaltyTier.GOLD, new BigDecimal("0.05"),
                LoyaltyTier.PLATINUM, new BigDecimal("0.10"));

        private final Clock clock;

        PricingEngine(Clock clock) {
            this.clock = clock;
        }

        PriceBreakdown calculate(Customer customer, List<OrderItem> items, Optional<Coupon> coupon) {
            BigDecimal subtotal = items.stream()
                    .map(OrderItem::lineTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal couponDiscount = coupon
                    .filter(c -> c.expiresAt().isAfter(clock.instant()))
                    .map(c -> subtotal.multiply(c.percentOff()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_EVEN)
                            .min(c.maxDiscount()))
                    .orElse(BigDecimal.ZERO);

            BigDecimal afterCoupon = subtotal.subtract(couponDiscount);

            BigDecimal tierDiscount = afterCoupon.multiply(TIER_RATES.get(customer.tier()));

            int totalQuantity = items.stream().mapToInt(OrderItem::quantity).sum();
            BigDecimal bulkDiscount = totalQuantity >= BULK_MIN_QUANTITY
                    ? afterCoupon.multiply(BULK_RATE)
                    : BigDecimal.ZERO;

            BigDecimal cap = subtotal.multiply(MAX_TOTAL_DISCOUNT_RATIO);
            BigDecimal excess = couponDiscount.add(tierDiscount).add(bulkDiscount).subtract(cap);
            if (excess.signum() > 0) {
                BigDecimal bulkCut = excess.min(bulkDiscount);
                bulkDiscount = bulkDiscount.subtract(bulkCut);
                excess = excess.subtract(bulkCut);
                tierDiscount = tierDiscount.subtract(excess.min(tierDiscount));
            }

            BigDecimal total = subtotal.subtract(couponDiscount).subtract(tierDiscount).subtract(bulkDiscount);

            return new PriceBreakdown(
                    scale(subtotal), scale(couponDiscount), scale(tierDiscount), scale(bulkDiscount), scale(total));
        }

        private static BigDecimal scale(BigDecimal value) {
            return value.setScale(2, RoundingMode.HALF_EVEN);
        }
    }
}
