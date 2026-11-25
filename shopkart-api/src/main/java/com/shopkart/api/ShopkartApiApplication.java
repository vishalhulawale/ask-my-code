package com.shopkart.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ShopkartApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShopkartApiApplication.class, args);
    }
}
