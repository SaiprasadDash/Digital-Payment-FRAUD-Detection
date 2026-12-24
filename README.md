# Digital Payment Fraud Detection

A banking backend built as Spring Boot microservices. Transfers are checked for fraud asynchronously over Kafka, risky ones require OTP verification, and failed verification triggers a refund using the Saga pattern.

> **Status: work in progress.** The flow below is the intended design. See [Known issues](#known-issues) before running it.

## Architecture

```mermaid
flowchart LR
    C[Client] --> G[API Gateway :8080]
    G --> A[Account :8081]
    G --> T[Transaction :8082]
    G --> P[Payment :8083]
    T -- Feign --> A
    T <-- Kafka --> F[Fraud Detection :8084]
    T -- Kafka --> N[Notification :8085]
    P -- Kafka --> N
    P --> R[Razorpay]
```

| Service | Port | Responsibility |
|---|---|---|
| `api-gateway` | 8080 | Routing and Redis-based rate limiting (10 req/s, burst 20) |
| `account-service` | 8081 | Accounts, balances, blocking |
| `transaction-service` | 8082 | Transfers, OTP verification, Saga compensation |
| `payment-service` | 8083 | Razorpay orders and webhooks |
| `fraud-detection-service` | 8084 | Rule-based fraud checks |
| `notification-service` | 8085 | Alerts (currently written to the log) |

## Tech stack

Java 21, Spring Boot, Spring Cloud Gateway, OpenFeign, Apache Kafka, Redis, MySQL 8, Razorpay, Docker Compose, Maven.

## How a transfer works

1. The transaction service debits the sender, saves the transfer as `PROCESSING` and publishes `transaction.initiated`.
2. The fraud service runs its checks.
3. A clean transfer is marked `COMPLETED`, and the receiver is credited.
4. A suspicious transfer moves to pending verification, and a 6-digit OTP (valid 5 minutes) is issued.
5. A correct OTP completes the transfer. A wrong OTP blocks the account and refunds the sender. An expired OTP refunds the sender.

### Fraud rules

| Rule | Flags when | Property |
|---|---|---|
| Velocity | More than 5 transactions in 60 seconds | `fraud.max-transaction-per-minute` |
| Unusual amount | Amount exceeds 5x the running average | `fraud.suspicious-amount-multiplier` |
| Balance drain | Amount exceeds 90% of the balance | `fraud.max-balance-percentage` |

The balance rule reads the balance after the debit in step 1.

## Getting started

### Prerequisites

JDK 21 and Docker with Docker Compose.

### 1. Clone and start the infrastructure

```bash
git clone https://github.com/SaiprasadDash/Digital-Payment-FRAUD-Detection.git
cd Digital-Payment-FRAUD-Detection
docker compose up -d
```

This starts MySQL, Redis, Zookeeper and Kafka.

### 2. Configure

`application.properties` files are not committed. Create one in each service's `src/main/resources/`, with `spring.application.name` and `server.port` from the table above.

Database services (`account`, `transaction`, `payment`; use `account_db`, `transaction_db`, `payment_db`):

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/account_db?createDatabaseIfNotExist=true
spring.datasource.username=root
spring.datasource.password=root
spring.jpa.hibernate.ddl-auto=update
```

Kafka (all services except the gateway; give each its own `group-id`):

```properties
spring.kafka.bootstrap-servers=localhost:9092
spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer
spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer
spring.kafka.consumer.group-id=<service-name>-group
spring.kafka.consumer.auto-offset-reset=earliest
spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer
spring.kafka.consumer.value-deserializer=org.springframework.kafka.support.serializer.JsonDeserializer
spring.kafka.consumer.properties.spring.json.trusted.packages=*
spring.kafka.consumer.properties.spring.json.use.type.headers=false
spring.kafka.consumer.properties.spring.json.value.default.type=java.util.HashMap
```

Service-specific:

```properties
# transaction, fraud-detection, api-gateway
spring.data.redis.host=localhost
spring.data.redis.port=6379

# transaction, fraud-detection
account.service.url=http://localhost:8081

# fraud-detection
fraud.max-transaction-per-minute=5
fraud.suspicious-amount-multiplier=5
fraud.max-balance-percentage=0.90

# payment
razorpay.key.id=${RAZORPAY_KEY_ID}
razorpay.key.secret=${RAZORPAY_KEY_SECRET}
```

Gateway routes (repeat for `transactions` on 8082 as `routes[1]` and `payments` on 8083 as `routes[2]`):

```properties
spring.cloud.gateway.server.webflux.routes[0].id=account-service
spring.cloud.gateway.server.webflux.routes[0].uri=http://localhost:8081
spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/v1/accounts/**
spring.cloud.gateway.server.webflux.routes[0].filters[0].name=RequestRateLimiter
spring.cloud.gateway.server.webflux.routes[0].filters[0].args[redis-rate-limiter.replenishRate]=10
spring.cloud.gateway.server.webflux.routes[0].filters[0].args[redis-rate-limiter.burstCapacity]=20
```

### 3. Run

In a separate terminal for each service:

```bash
cd account-service
./mvnw spring-boot:run
```

## API

Base URL: `http://localhost:8080/api/v1`

| Method | Endpoint | Description |
|---|---|---|
| POST | `/accounts` | Create an account |
| GET | `/accounts/{accountNumber}` | Account details |
| GET | `/accounts/{accountNumber}/balance` | Balance |
| PUT | `/accounts/{accountNumber}/block` | Block an account |
| PUT | `/accounts/{accountNumber}/deduct` | Internal: debit |
| PUT | `/accounts/{accountNumber}/credit` | Internal: credit |
| POST | `/transactions/transfer` | Start a transfer |
| GET | `/transactions/{id}` | Transfer status |
| GET | `/transactions/account/{accountNumber}` | Outgoing history |
| POST | `/transactions/{id}/verify?otp=123456` | Verify OTP |
| POST | `/payments/create-order` | Create a Razorpay order |
| POST | `/payments/webhook` | Razorpay webhook |

Example transfer:

```json
{
  "senderAccountNumber": "123456789012",
  "receiverAccountNumber": "987654321098",
  "amount": 2500,
  "description": "Rent"
}
```

## Known issues

Found by reading the code:

- [ ] `TransactionEventConsumer` calls `procssCleanResult`, which does not exist (the method is `processTransaction`), so the transaction service will not compile.
- [ ] Topic names differ: `verfication.required` / `verification.required` and `fraud.check.required` / `fraud.check.clean`.
- [ ] The OTP Redis key is written with a trailing colon and read without it, so every OTP appears expired.
- [ ] `deduct` and `credit` take `amount` as a path variable that is not in the URL. It should be a request parameter.
- [ ] `{transactionID}` in mappings does not match the `transactionId` parameter name.
- [ ] `AccountEventConsumer` never gets `accountService` injected, reads `reciverAccountNumber`, and casts the amount straight to `BigDecimal`.
- [ ] `@NotBlank` on `BigDecimal` and enum fields makes request validation fail.
- [ ] Account creation stores the `accountNumber` request field as the holder name.
- [ ] Notification messages have missing format arguments or cast numeric amounts to `String`.
- [ ] The webhook does not verify Razorpay signatures and listens for `payment.completed` instead of `payment.captured`.
- [ ] There is no authentication, and internal debit and credit endpoints are exposed through the gateway.