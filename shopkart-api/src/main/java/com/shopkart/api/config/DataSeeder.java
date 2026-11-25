package com.shopkart.api.config;

import com.shopkart.api.entity.AppUser;
import com.shopkart.api.entity.Product;
import com.shopkart.api.entity.Role;
import com.shopkart.api.repository.ProductRepository;
import com.shopkart.api.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Loads demo users and products at startup, because the H2 database starts empty every time.
 * Demo credentials (local development only):
 *   admin / Admin@123  (ADMIN)
 *   user  / User@1234  (USER)
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository, ProductRepository productRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() == 0) {
            userRepository.save(new AppUser("admin", passwordEncoder.encode("Admin@123"), Role.ADMIN));
            userRepository.save(new AppUser("user", passwordEncoder.encode("User@1234"), Role.USER));
            log.info("Seeded demo users: admin (ADMIN), user (USER)");
        }

        if (productRepository.count() == 0) {
            productRepository.saveAll(List.of(
                    new Product("KB-101", "Mechanical Keyboard", "87-key, brown switches", new BigDecimal("4499.00"), 25),
                    new Product("MS-202", "Wireless Mouse", "2.4 GHz, silent clicks", new BigDecimal("1299.00"), 60),
                    new Product("MN-303", "27-inch Monitor", "QHD IPS, 75 Hz", new BigDecimal("18999.00"), 8),
                    new Product("HD-404", "Noise-Cancelling Headphones", "Over-ear, 30h battery", new BigDecimal("9999.00"), 15),
                    new Product("CB-505", "USB-C Cable", "1 m, 100 W", new BigDecimal("399.00"), 200),
                    new Product("DK-606", "Laptop Dock", "USB-C, dual HDMI", new BigDecimal("6999.00"), 3)));
            log.info("Seeded {} demo products", productRepository.count());
        }
    }
}
