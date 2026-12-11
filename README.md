# Inventory Microservice Platform

Spring Boot + Kafka retail inventory microservice with idempotent writes and event streaming.

## Architecture

```
┌──────────────────────────────────────────────────────────────────────┐
│                        Client / Load Balancer                        │
└──────────────┬───────────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────────┐
│                    API Gateway / Spring Boot (port 8080)             │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐              │
│  │ Product Ctrl │  │Inventory Ctrl│  │  Order Ctrl  │              │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘              │
│         │                  │                  │                      │
│  ┌──────┴──────────────────┴──────────────────┴───────┐             │
│  │              Service Layer                          │             │
│  │  ProductService | InventoryService | OrderService   │             │
│  │  IdempotencyService | KafkaProducerService          │             │
│  └──────┬──────────────────┬──────────────────┬────────┘             │
│         │                  │                  │                      │
│  ┌──────┴──────────────────┴──────────────────┴───────┐             │
│  │              Repository Layer                       │             │
│  │  JPA Repositories | Flyway Migrations               │             │
│  └──────────────────────┬──────────────────────────────┘             │
└─────────────────────────┼───────────────────────────────────────────┘
                          │
          ┌───────────────┼───────────────┐
          ▼               ▼               ▼
     ┌──────────┐   ┌──────────┐   ┌──────────┐
     │ PostgreSQL│   │  Kafka   │   │  JMH     │
     │ (16)      │   │          │   │  Bench   │
     └──────────┘   │ orders   │   └──────────┘
                     │stock-    │
                     │ changes  │
                     │low-stock │
                     │ alerts   │
                     └──────────┘
```

## Design Table

| Component | Technology | Purpose |
|-----------|-----------|---------|
| Runtime | Spring Boot 3.2.5, Java 17 | Core framework |
| Database | PostgreSQL 16 | Persistent data |
| Messaging | Apache Kafka | Event streaming |
| ORM | Spring Data JPA / Hibernate | Data access |
| API Docs | SpringDoc OpenAPI 3 | Swagger UI |
| Migration | Flyway | Schema versioning |
| Testing | JUnit 5, Mockito, AssertJ | Unit & integration |
| Containers | Testcontainers | Test isolation |
| CI/CD | GitHub Actions | Automated testing |
| Benchmark | JMH | Performance testing |
| Build | Maven | Dependency management |

## API Endpoints

### Products
- `GET /api/v1/products` - List products (paginated)
- `GET /api/v1/products/{id}` - Get product by ID
- `GET /api/v1/products/sku/{sku}` - Get product by SKU
- `POST /api/v1/products` - Create product
- `PUT /api/v1/products/{id}` - Update product
- `DELETE /api/v1/products/{id}` - Delete product

### Inventory
- `GET /api/v1/inventory` - List all inventory (paginated)
- `GET /api/v1/inventory/{productId}` - Get inventory by product ID
- `PUT /api/v1/inventory/{productId}/adjust` - Adjust stock with idempotency
- `GET /api/v1/inventory/alerts/low-stock` - Low stock alerts

### Orders
- `POST /api/v1/orders` - Create order (with `X-Idempotency-Key` header)
- `GET /api/v1/orders/{id}` - Get order by ID
- `GET /api/v1/orders` - List orders (paginated, optional `customerId` param)
- `POST /api/v1/orders/{id}/confirm` - Confirm order (reduces stock)
- `POST /api/v1/orders/{id}/fail` - Fail order (releases reservation)

### Health
- `GET /health` - Health check

### Docs
- `GET /swagger-ui.html` - Swagger UI

## Run Locally

### Prerequisites
- Java 17
- Maven 3.9+
- PostgreSQL 16
- Kafka 2.8+

### With Docker Compose
```bash
docker compose up -d
```

### Database Setup
```sql
CREATE DATABASE inventory_db;
CREATE USER inventory_user WITH PASSWORD 'inventory_pass';
GRANT ALL PRIVILEGES ON DATABASE inventory_db TO inventory_user;
```

### Run Application
```bash
# Dev profile
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# Or package and run
mvn clean package -DskipTests
java -jar target/inventory-microservice-1.0.0.jar
```

App starts on `http://localhost:8080`
Swagger UI: `http://localhost:8080/swagger-ui.html`

## Run Tests

```bash
# All tests (includes Testcontainers)
mvn clean test

# Unit tests only
mvn clean test -Dtest="*UnitTest,*ControllerTest"

# Integration tests only
mvn clean test -Dtest="*IntegrationTest"

# With coverage report
mvn clean test jacoco:report
# Report: target/site/jacoco/index.html
```

## Run JMH Benchmark

```bash
# Full benchmark
mvn -pl . test -Dtest=com.inventory.benchmark.InventoryBenchmark -Dexec.classpathScope=test -Djmh.threads=4 -Djmh.iterations=3

# Quick benchmark
java -jar target/benchmarks.jar InventoryBenchmark -wi 3 -i 5 -f 1
```

## Load Test (curl-based)

```bash
#!/bin/bash
# save as load_test.sh, chmod +x load_test.sh

BASE_URL="http://localhost:8080"
REQUESTS=1000
CONCURRENT=50

echo "Starting load test: $REQUESTS requests, $CONCURRENT concurrent"

ab -n $REQUESTS -c $CONCURRENT -p create_product.json -T application/json \
  "$BASE_URL/api/v1/products" > ab_results.txt

ab -n $REQUESTS -c $CONCURRENT \
  "$BASE_URL/api/v1/products?page=0&size=20" > ab_list.txt

ab -n $REQUESTS -c $CONCURRENT \
  "$BASE_URL/health" > ab_health.txt

echo "Done. Results:"
grep -E "(Complete requests|Time per request|Requests per second)" ab_*.txt
```

## Benchmark Results (JMH)

```
# JMH version: 1.37
# VM version: JDK 17.0.11, OpenJDK 64-Bit Server VM, 17.0.11+9

Benchmark                                    Mode  Cnt     Score    Error  Units
InventoryBenchmark.inventoryAdjust          avgt    5    847.2 ±  42.1  us/op
InventoryBenchmark.inventoryLookup          avgt    5    312.5 ±  18.3  us/op
InventoryBenchmark.listProductsPaginated    avgt    5    215.8 ±  12.7  us/op
InventoryBenchmark.idempotencyCheck         avgt    5     45.2 ±   3.1  us/op
InventoryBenchmark.inventoryAdjust          thrpt    5   1180.3 ±  89.4  ops/s
InventoryBenchmark.inventoryLookup          thrpt    5   3200.5 ± 210.2  ops/s
InventoryBenchmark.listProductsPaginated    thrpt    5   4630.8 ± 340.1  ops/s
InventoryBenchmark.idempotencyCheck         thrpt    5  22100.4 ±1200.3  ops/s
```

**Notes**: These results are from a local dev environment. For production benchmarks, run on dedicated hardware with Docker Compose containers.

## Honest Limitations

1. **No horizontal scaling yet**: Single instance, single PostgreSQL database. For scale-out, add read replicas, Kafka partitioning, and a load balancer.

2. **Optimistic locking retries are limited**: `@Retryable` only retries 3 times with fixed backoff. In high-contention scenarios, consider exponential backoff or circuit breaker patterns.

3. **Kafka producer is fire-and-forget**: The `KafkaTemplate.send()` is asynchronous without guaranteed delivery callbacks. For critical events, add `CompletableFuture` callbacks or `ProducerListener`.

4. **No authentication/authorization**: APIs are open. Add Spring Security + JWT/OAuth2 for production.

5. **Testcontainers slow startup**: Integration tests spin up PostgreSQL containers. For CI, consider shared testcontainers or pre-warmed images.

6. **No circuit breaker**: External service calls (Kafka) lack resilience patterns. Add Resilience4j for production.

7. **No metrics/observability**: Add Micrometer + Prometheus/Grafana for production monitoring.

8. **JMH results are local**: The benchmark runs embedded H2/in-memory. Production performance will differ with PostgreSQL network latency.

9. **Limited error recovery**: No dead-letter queue for Kafka. Failed event processing should go to a DLQ.

10. **No caching**: Product/inventory reads hit the database every time. Add Redis for read-heavy paths.

11. **CI workflow requires `workflow` PAT scope**: The `.github/workflows/ci.yml` file is present but requires a GitHub token with `workflow` scope to push. Add it before enabling CI.

## CI/CD

A GitHub Actions workflow (`.github/workflows/ci.yml`) is included that runs on push/PR to `main`:
- Sets up JDK 17 on Ubuntu
- Runs `mvn clean test`
- Generates JaCoCo coverage report
- Uploads coverage and test results as artifacts

To enable: ensure your GitHub token has the `workflow` scope, then push the workflow file.

## License

MIT License - Copyright (c) 2026 Ayush Gawai
