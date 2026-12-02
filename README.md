# Order Service

Foundation for the e-commerce Order Microservice, built with Java 21, Spring Boot, Maven, PostgreSQL, and Apache Kafka.

## Prerequisites

- Java 21
- Maven 3.9+
- PostgreSQL and Kafka available when the application starts

## Run locally

The application reads infrastructure settings from environment variables. Defaults in `application.yml` target local services and do not contain credentials.

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/order_service"
$env:DB_USERNAME="order_service"
$env:DB_PASSWORD="your-password"
$env:KAFKA_BOOTSTRAP_SERVERS="localhost:9092"

mvn spring-boot:run
```

The health endpoint is available at `http://localhost:8080/actuator/health`.

To build and test without starting the application:

```powershell
mvn clean test
```

## Configuration

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_APPLICATION_NAME` | `order-service` | Spring application name |
| `SERVER_PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/order_service` | PostgreSQL JDBC URL |
| `DB_USERNAME` | `order_service` | PostgreSQL username |
| `DB_PASSWORD` | empty | PostgreSQL password |
| `JPA_DDL_AUTO` | `validate` | Hibernate schema validation mode |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker addresses |
| `FLYWAY_ENABLED` | `true` | Runs the schema migrations in `db/migration` |
| `KAFKA_CONSUMER_GROUP_ID` | `order-service` | Kafka consumer group |
| `KAFKA_AUTO_OFFSET_RESET` | `earliest` | Kafka offset reset policy |
| `KAFKA_SEND_TIMEOUT` | `10s` | Max wait for a payment request publish to be acknowledged |
| `KAFKA_TOPIC_ORDER_REQUESTED` | `order.requested` | Inbound checkout topic |
| `KAFKA_TOPIC_PAYMENT_REQUEST` | `payment.request` | Outbound payment request topic |
| `KAFKA_TOPIC_PAYMENT_RESPONSE` | `payment.response` | Inbound payment result topic |
| `INVENTORY_SERVICE_BASE_URL` | `http://localhost:8081` | Inventory service base URL (provisional contract) |
| `INVENTORY_CONNECT_TIMEOUT` | `2s` | Inventory connect timeout |
| `INVENTORY_READ_TIMEOUT` | `5s` | Inventory read timeout |
| `MANAGEMENT_HEALTH_SHOW_DETAILS` | `never` | Actuator health detail visibility |

## Processing flow

1. `OrderConsumer` reads an `OrderRequested` event, validates it, and calls `OrderService.processOrderRequest`.
2. The service checks the total, handles duplicate `checkoutId` values, and reserves stock through `InventoryClient`.
3. The order is saved with status `PENDING_PAYMENT`, then a `PaymentRequested` event is published.
4. `PaymentConsumer` applies the `PaymentResult` (`SUCCEEDED` moves the order to `CONFIRMED`, `FAILED` moves it to `CANCELLED`). Duplicate results are ignored and conflicting results are rejected.
5. Failed events go to the dead-letter topic after retries, or immediately when they are non-retryable.

REST endpoints: `GET /api/orders/{orderId}` and `GET /api/orders/user/{userId}`. Swagger UI: `/swagger-ui.html`.

Pending integration items: confirm the inventory reservation contract and its idempotency on `checkoutId`, service-to-service authentication, Kafka topic and dead-letter topic provisioning, a transactional outbox for the publish-after-commit gap, stock release on payment failure, and Payment Service idempotency by `orderId`.