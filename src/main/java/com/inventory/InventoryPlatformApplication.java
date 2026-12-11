package com.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.retry.annotation.EnableRetry;

@SpringBootApplication
@EnableRetry
public class InventoryPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryPlatformApplication.class, args);
    }
}
