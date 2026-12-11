package com.inventory.benchmark;

import com.inventory.entity.IdempotencyRecord;
import com.inventory.entity.Inventory;
import com.inventory.entity.Product;
import com.inventory.repository.IdempotencyRecordRepository;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.ProductRepository;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@ActiveProfiles("test")
@State(org.openjdk.jmh.annotations.Scope.Benchmark)
public class InventoryBenchmark {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    private List<Product> products;
    private List<Inventory> inventories;

    @Setup
    public void setup() {
        productRepository.deleteAll();
        inventoryRepository.deleteAll();
        idempotencyRecordRepository.deleteAll();

        products = new java.util.ArrayList<>();
        inventories = new java.util.ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            Product p = Product.builder()
                .sku("BENCH-" + i)
                .name("Benchmark Product " + i)
                .description("Description " + i)
                .price(new BigDecimal("10.00"))
                .category("Benchmark")
                .build();
            products.add(p);
        }
        products = productRepository.saveAll(products);

        for (Product p : products) {
            Inventory inv = Inventory.builder()
                .productId(p.getId())
                .quantity(1000)
                .reservedQuantity(0)
                .reorderThreshold(10)
                .build();
            inventories.add(inv);
        }
        inventories = inventoryRepository.saveAll(inventories);
    }

    @Benchmark
    @BenchmarkMode({org.openjdk.jmh.annotations.Mode.AverageTime, org.openjdk.jmh.annotations.Mode.Throughput})
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public void inventoryLookup(org.openjdk.jmh.infra.Blackhole bh) {
        int idx = (int) (Math.random() * inventories.size());
        Inventory inv = inventoryRepository.findByProductId(inventories.get(idx).getProductId()).orElse(null);
        bh.consume(inv);
    }

    @Benchmark
    @BenchmarkMode({org.openjdk.jmh.annotations.Mode.AverageTime, org.openjdk.jmh.annotations.Mode.Throughput})
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public void inventoryAdjust(org.openjdk.jmh.infra.Blackhole bh) {
        int idx = (int) (Math.random() * inventories.size());
        Inventory inv = inventories.get(idx);
        inv.setQuantity(inv.getQuantity() + 1);
        Inventory saved = inventoryRepository.save(inv);
        bh.consume(saved);
    }

    @Benchmark
    @BenchmarkMode({org.openjdk.jmh.annotations.Mode.AverageTime})
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public void listProductsPaginated(org.openjdk.jmh.infra.Blackhole bh) {
        var page = productRepository.findAll(org.springframework.data.domain.PageRequest.of(0, 20));
        bh.consume(page);
    }

    @Benchmark
    @BenchmarkMode({org.openjdk.jmh.annotations.Mode.AverageTime})
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public void idempotencyCheck(org.openjdk.jmh.infra.Blackhole bh) {
        boolean exists = idempotencyRecordRepository.existsByKey("benchmark-key-" + (int)(Math.random() * 100));
        bh.consume(exists);
    }

    public static void main(String[] args) throws Exception {
        Options opt = new OptionsBuilder()
            .include(InventoryBenchmark.class.getSimpleName())
            .forks(1)
            .warmupIterations(3)
            .measurementIterations(5)
            .mode(org.openjdk.jmh.annotations.Mode.AverageTime)
            .timeUnit(TimeUnit.MICROSECONDS)
            .build();
        new Runner(opt).run();
    }
}
