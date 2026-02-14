# Movie Booking System

A production-grade seat-locking movie booking system built with **Spring Boot**, **Redis**, and **PostgreSQL** (H2 for local dev).

## Architecture Overview

```
User → [REST API] → Controllers → Service Interfaces → Implementations
                                       ↓                      ↓
                              BookingService ←→ SeatLockService (Redis SET NX)
                                   ↓                      ↓
                              Repositories ←→ PostgreSQL / H2 (JPA)
                                   ↓
                              PaymentGatewayClient → 3rd Party Payment
                                   ↓
Payment Provider → [Webhook] → PaymentWebhookController → BookingService
                                   ↓
                              BookingExpiryScheduler (periodic cleanup)
```

### Docker Architecture

```
┌─────────────────────────────────────────────────┐
│                docker-compose                    │
│                                                  │
│  ┌────────────┐  ┌──────────┐  ┌─────────────┐ │
│  │  Spring     │  │ Postgres │  │    Redis     │ │
│  │  Boot App   │──│   :5432  │  │    :6379    │ │
│  │   :8080     │  │          │  │             │ │
│  └──────┬──────┘  └──────────┘  └─────────────┘ │
│         │                                        │
└─────────┼────────────────────────────────────────┘
          │
    localhost:8080
```

### Booking Flow

```
1. User selects seats → POST /api/bookings
   ├── Validate user, event, seat availability
   ├── Check if seats already locked by same user (handles retries)
   ├── Sort seat IDs (deadlock avoidance)
   ├── Create Booking (status = INITIATED)
   ├── Lock seats in Redis (SET NX with TTL)
   ├── Lock seats in DB (status = LOCKED, atomic WHERE status = 'AVAILABLE')
   ├── Transition booking to LOCKED
   ├── Create payment order with PaymentGatewayClient
   └── Return: bookingId, bookingNumber, seats, totalAmount, expiry, paymentUrl

2. Payment provider sends webhook → POST /webhooks/payment
   ├── Verify HMAC signature
   ├── event = "payment.captured":
   │   ├── Booking: LOCKED → CONFIRMED
   │   ├── Seats: LOCKED → RESERVED
   │   └── Create Tickets (one per seat, with ticketNumber)
   └── event = "payment.failed":
       ├── Seats: LOCKED → AVAILABLE
       ├── Redis locks deleted
       └── Booking: LOCKED → CANCELLED

3. Booking expires (scheduler every 60s with grace period):
   ├── Seats: LOCKED → AVAILABLE
   ├── Redis locks deleted
   └── Booking: LOCKED → EXPIRED
```

### State Machine

```
INITIATED → LOCKED → CONFIRMED → CANCELLED
                  → EXPIRED
                  → CANCELLED
```

### Redis Key Structure

```
Key:   seat_lock:{eventId}_{seatId}
Value: userId:bookingId
TTL:   configurable (default 600s = 10 min)
```

## Quick Start

### Option 1: Docker (Recommended)

The fastest way to get up and running. Requires only **Docker** and **Docker Compose**.

```bash
cd movie-booking-system
docker compose up --build
```

This starts three containers:

| Service      | Container                | Port  | Description                |
|-------------|--------------------------|-------|----------------------------|
| **app**     | moviebooking-app         | 8080  | Spring Boot application    |
| **postgres**| moviebooking-postgres    | 5432  | PostgreSQL 16 (persistent) |
| **redis**   | moviebooking-redis       | 6379  | Redis 7 (seat locks)       |

The app is ready when you see: `Started MovieBookingApplication`.

```bash
# Verify it's running
curl http://localhost:8080/actuator/health

# Stop everything
docker compose down

# Stop and remove all data (fresh start)
docker compose down -v
```

### Option 2: Local Development (H2 + Embedded Redis)

Requires **Java 17+** and **Maven 3.8+**.

```bash
cd movie-booking-system
mvn spring-boot:run
```

The app starts on `http://localhost:8080` with:
- **H2** in-memory database (auto-created, seeded with sample data)
- **Embedded Redis** (starts automatically on port 6379)
- **H2 Console**: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:moviebookingdb`)

> If you have Redis running externally, the embedded one will be skipped.

## Running Tests

```bash
mvn test
```

42 unit tests covering all `BookingService` scenarios:
- `initiateBooking`: 15 tests (happy path, retries, lock failures, payment failures, stale locks)
- `confirmBooking`: 6 tests (success, expired/cancelled auto-refund, idempotent retry, duplicate charge refund)
- `handlePaymentFailure`: 4 tests (success, already expired/cancelled)
- `cancelBooking`: 8 tests (locked/confirmed, full/partial/no refund, ownership)
- `expireBookings`: 3 tests (batch processing, fault tolerance)
- Query methods: 5 tests

## Seed Data

> The app comes pre-loaded with users, venues, events, and seats so you can start testing immediately without any setup. You can also register new users via `POST /api/users/register`.

### Users

| ID         | Name           | Email                | Phone      |
|------------|----------------|----------------------|------------|
| `user-001` | Aaditya Kumar  | aaditya@example.com  | 9876543210 |
| `user-002` | Mayank Baid    | mayank@example.com   | 9876543211 |
| `user-003` | Priya Patel    | priya@example.com    | 9876543212 |

### Venues

| ID          | Name                       | Location              |
|-------------|----------------------------|-----------------------|
| `venue-001` | PVR Cinemas - Phoenix Mall | Lower Parel, Mumbai   |
| `venue-002` | INOX - Nariman Point       | Nariman Point, Mumbai |

### Events (Movies)

| ID          | Movie                  | Venue       | Seats | When       | Language | Genre            |
|-------------|------------------------|-------------|-------|------------|----------|------------------|
| `event-001` | The Dark Knight Rises  | `venue-001` | 20    | Now + 3d   | English  | Action/Thriller  |
| `event-002` | Inception              | `venue-001` | 20    | Now + 5d   | English  | Sci-Fi/Thriller  |
| `event-003` | Interstellar           | `venue-002` | 15    | Now + 7d   | English  | Sci-Fi/Drama     |

### Seats (per event)

Each event has seats across 4 rows with tiered pricing:

| Row | Seats   | Price (event-001) | Price (event-002) | Price (event-003) |
|-----|---------|--------------------|--------------------|-------------------|
| A   | A1 - A5 | 450                | 400                | 500               |
| B   | B1 - B5 | 350                | 300                | 400               |
| C   | C1 - C5 | 300                | 250                | 300               |
| D   | D1 - D5 | 250                | 200                | *(no row D)*      |

Seat IDs follow the pattern `seat-e{eventNum}-{seatNum}`, e.g. `seat-e1-01` for event-001 seat A1, `seat-e2-06` for event-002 seat B1.

## API Reference

### Events

| Method | Endpoint                               | Description                |
|--------|----------------------------------------|----------------------------|
| GET    | `/api/events`                          | List upcoming events       |
| GET    | `/api/events/{eventId}`                | Get event details          |
| GET    | `/api/events/{eventId}/seats`          | Get all seats (with status)|
| GET    | `/api/events/{eventId}/seats/available`| Get available seats only   |

### Bookings

| Method | Endpoint                                           | Description                          |
|--------|----------------------------------------------------|--------------------------------------|
| POST   | `/api/bookings`                                    | Initiate booking (lock seats)        |
| POST   | `/api/bookings/{bookingId}/cancel?userId={userId}` | Cancel a booking (refund calculated) |
| GET    | `/api/bookings/{bookingId}`                        | Get booking details                  |
| GET    | `/api/bookings/user/{userId}`                      | List user's bookings                 |

### Payment

| Method | Endpoint                       | Description                                                  |
|--------|--------------------------------|--------------------------------------------------------------|
| POST   | `/api/test/payment/simulate`   | **Dev/test**: simulate payment success or failure            |
| POST   | `/webhooks/payment`            | **Production**: real payment webhook (HMAC verified)         |

> The simulation endpoint calls the exact same service code as the real webhook — no shortcuts. When you plug in Razorpay/Stripe, the real webhook handles it; the simulation endpoint stays for testing.

### Users

| Method | Endpoint              | Description        |
|--------|-----------------------|--------------------|
| POST   | `/api/users/register` | Register new user  |
| GET    | `/api/users/{userId}` | Get user details   |
| GET    | `/api/users`          | List all users     |

### Health Check (Actuator)

| Method | Endpoint              | Description                                    |
|--------|-----------------------|------------------------------------------------|
| GET    | `/actuator/health`    | App health with DB and Redis status            |
| GET    | `/actuator/info`      | Application info                               |

```bash
curl http://localhost:8080/actuator/health
```

Response (all systems healthy):

```json
{
  "status": "UP",
  "components": {
    "db": {
      "status": "UP",
      "details": {
        "database": "PostgreSQL",
        "validationQuery": "isValid()"
      }
    },
    "diskSpace": {
      "status": "UP"
    },
    "ping": {
      "status": "UP"
    },
    "redis": {
      "status": "UP",
      "details": {
        "version": "7.x"
      }
    }
  }
}
```

> `show-details: always` is configured so DB and Redis health are visible. In production, consider setting it to `when-authorized`.

## Design Note: userId in Request Body

> In a production system, `userId` would be extracted from an authentication token (JWT / session) in the request headers — never passed in the body. For this MVP, we pass `userId` in the request body (for bookings) and as a query parameter (for cancellation) to keep the focus on the booking domain logic without introducing an auth layer and also reduce the testing burden.

## Configuration

All booking behavior is driven by `BookingConfig.java` (a typed `@ConfigurationProperties` POJO) and `application.yml`. You can tweak values without touching code.

### Key Properties (`application.yml`)

| Property | Default | What it controls |
|----------|---------|------------------|
| `booking.default-lock-duration-sec` | `600` (10 min) | How long seats stay locked after booking initiation. Reduce to `30`-`60` for faster testing. |
| `booking.payment-grace-period-sec` | `120` (2 min) | Extra time after lock expiry before the scheduler marks the booking as EXPIRED. Allows in-flight payments to land. Set to `0` for instant expiry in tests. |
| `booking.expiry-check-interval-ms` | `60000` (60s) | How often the scheduler scans for expired bookings. Set to `5000`-`10000` for faster expiry during testing. |
| `booking.booking-number-prefix` | `BKG` | Human-readable prefix for booking numbers (e.g. `BKG-a1b2c3d4`). |
| `booking.ticket-number-prefix` | `TKT` | Human-readable prefix for ticket numbers (e.g. `TKT-e5f6g7h8`). |
| `payment.webhook.secret` | `default-webhook-secret-change-in-prod` | HMAC secret used to verify real payment webhooks. Not needed if using the simulation endpoint. |

### How to change values for testing

**Local (H2)** — edit `src/main/resources/application.yml` directly:

```yaml
booking:
  default-lock-duration-sec: 30       # seats lock for only 30 seconds
  payment-grace-period-sec: 0         # no grace — expire immediately
  expiry-check-interval-ms: 5000      # scheduler runs every 5 seconds
```

**Docker** — override via environment variables in `docker-compose.yml`:

```yaml
environment:
  BOOKING_DEFAULT_LOCK_DURATION_SEC: 30
  BOOKING_PAYMENT_GRACE_PERIOD_SEC: 0
  BOOKING_EXPIRY_CHECK_INTERVAL_MS: 5000
```

> Spring Boot automatically maps environment variables to properties — `BOOKING_DEFAULT_LOCK_DURATION_SEC` maps to `booking.default-lock-duration-sec`.

### Config files at a glance

| File | Purpose |
|------|---------|
| `application.yml` | Default profile — H2 in-memory DB, embedded Redis, all booking config |
| `application-docker.yml` | Docker profile — overrides DB to PostgreSQL, Redis to container host |
| `BookingConfig.java` | Typed Java POJO that binds `booking.*` properties. Also provides a `Clock` bean (replaceable with `Clock.fixed()` in tests for time-dependent logic). |

---

## Example: Full Booking Flow (Copy-Paste Curls)

### Step 1: Browse movies

```bash
curl -s http://localhost:8080/api/events | python3 -m json.tool
```

### Step 2: Check available seats

```bash
curl -s http://localhost:8080/api/events/event-001/seats/available | python3 -m json.tool
```

### Step 3: Initiate booking (locks seats for 10 min)

```bash
curl -s -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user-001",
    "eventId": "event-001",
    "seatIds": ["seat-e1-01", "seat-e1-02"]
  }' | python3 -m json.tool
```

Note the `bookingId` from the response — you'll use it in the next step.

### Step 4a: Payment SUCCESS

```bash
curl -s -X POST http://localhost:8080/api/test/payment/simulate \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": "<bookingId from step 3>",
    "success": true
  }' | python3 -m json.tool
```

Booking becomes **CONFIRMED**, seats become **RESERVED**, tickets are created.

### Step 4b: Payment FAILURE

Use this *instead of* Step 4a to test the failure path.

```bash
curl -s -X POST http://localhost:8080/api/test/payment/simulate \
  -H "Content-Type: application/json" \
  -d '{
    "bookingId": "<bookingId from step 3>",
    "success": false
  }' | python3 -m json.tool
```

Booking becomes **CANCELLED**, seats are released back to **AVAILABLE**.

### Step 5: View your bookings

```bash
curl -s http://localhost:8080/api/bookings/user/user-001 | python3 -m json.tool
```

### Step 6: Cancel a confirmed booking

```bash
curl -s -X POST "http://localhost:8080/api/bookings/<bookingId>/cancel?userId=user-001" \
  | python3 -m json.tool
```

### Step 7: Get a specific booking

```bash
curl -s http://localhost:8080/api/bookings/<bookingId> | python3 -m json.tool
```

> **How does this relate to real payments?** The `/api/test/payment/simulate` endpoint calls the exact same `confirmBooking()` / `handlePaymentFailure()` service methods as the real webhook at `/webhooks/payment`. When you integrate Razorpay or Stripe, their servers call the webhook directly with HMAC-signed payloads. The simulation endpoint stays available for testing.

## Cancellation Refund Policy

| Time before event | Refund     |
|-------------------|------------|
| 48+ hours         | 100% (Full)|
| 24-48 hours       | 50%        |
| Less than 24 hours| 0%         |

## Project Structure

```
movie-booking-system/
├── Dockerfile                               # Multi-stage build (Maven → JRE Alpine)
├── docker-compose.yml                       # App + PostgreSQL + Redis
├── .dockerignore
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/moviebooking/
    │   │   ├── MovieBookingApplication.java          # Entry point (@EnableScheduling)
    │   │   ├── config/
    │   │   │   ├── BookingConfig.java                # Typed config POJO
    │   │   │   ├── EmbeddedRedisConfig.java          # Auto-start embedded Redis (local dev only)
    │   │   │   └── RedisConfig.java                  # Redis template bean
    │   │   ├── controller/
    │   │   │   ├── BookingController.java            # Booking REST endpoints
    │   │   │   ├── EventController.java              # Event REST endpoints
    │   │   │   └── UserController.java               # User REST endpoints
    │   │   ├── webhook/
    │   │   │   └── PaymentWebhookController.java     # Async payment webhook (HMAC verified)
    │   │   ├── dto/
    │   │   │   ├── ApiResponse.java                  # Standard API wrapper
    │   │   │   ├── BookingRequest.java               # Booking request DTO
    │   │   │   ├── BookingResponse.java              # Booking response with seats/tickets/paymentUrl
    │   │   │   ├── CancellationResponse.java         # Cancellation response with refund details
    │   │   │   ├── EventResponse.java                # Event details with metadata
    │   │   │   ├── PaymentWebhookPayload.java        # Webhook payload from payment provider
    │   │   │   ├── SeatResponse.java                 # Seat DTO
    │   │   │   └── UserRequest.java                  # User registration request
    │   │   ├── exception/
    │   │   │   ├── BookingException.java             # Base exception with ErrorCode
    │   │   │   ├── BookingExpiredException.java
    │   │   │   ├── ErrorCode.java                    # Centralized error codes enum
    │   │   │   ├── GlobalExceptionHandler.java       # @RestControllerAdvice
    │   │   │   ├── InvalidBookingStateException.java
    │   │   │   ├── ResourceNotFoundException.java
    │   │   │   └── SeatNotAvailableException.java
    │   │   ├── mapper/
    │   │   │   ├── BookingMapper.java                # Booking entity → BookingResponse
    │   │   │   ├── EventMapper.java                  # Event entity → EventResponse
    │   │   │   └── SeatMapper.java                   # Seat entity → SeatResponse
    │   │   ├── model/
    │   │   │   ├── Booking.java                      # @Version, transitionTo(), bookingNumber
    │   │   │   ├── Event.java                        # pricePerSeat, genre, language
    │   │   │   ├── Seat.java                         # @Version, per-seat price
    │   │   │   ├── Ticket.java                       # ticketNumber
    │   │   │   ├── User.java
    │   │   │   ├── Venue.java
    │   │   │   └── enums/
    │   │   │       ├── EventType.java                # MOVIE
    │   │   │       └── SeatStatus.java               # AVAILABLE, LOCKED, RESERVED
    │   │   ├── repository/
    │   │   │   ├── BookingRepository.java            # findByPaymentOrderId, etc.
    │   │   │   ├── EventRepository.java
    │   │   │   ├── SeatRepository.java               # Atomic lock/release/confirm
    │   │   │   ├── TicketRepository.java
    │   │   │   ├── UserRepository.java
    │   │   │   └── VenueRepository.java
    │   │   ├── scheduler/
    │   │   │   └── BookingExpiryScheduler.java       # Periodic cleanup with grace period
    │   │   ├── service/
    │   │   │   ├── IBookingService.java              # Booking service interface
    │   │   │   ├── IEventService.java                # Event service interface
    │   │   │   ├── ISeatLockService.java             # Seat lock service interface
    │   │   │   ├── PaymentGatewayClient.java         # Payment gateway interface
    │   │   │   ├── BookingService.java               # Core orchestrator
    │   │   │   ├── EventService.java
    │   │   │   ├── MockPaymentGateway.java           # Mock payment (swap for Razorpay/Stripe)
    │   │   │   ├── SeatLockService.java              # Redis + DB dual-layer locking
    │   │   │   └── UserService.java
    │   │   ├── statemachine/
    │   │   │   └── BookingStatus.java                # INITIATED, LOCKED, CONFIRMED, EXPIRED, CANCELLED
    │   │   ├── strategy/
    │   │   │   ├── CancellationStrategy.java         # Refund strategy interface
    │   │   │   ├── CancellationStrategyFactory.java  # Factory: selects by hours-to-event
    │   │   │   ├── FullRefundStrategy.java           # 100% refund (48+ hours)
    │   │   │   ├── PartialRefundStrategy.java        # 50% refund (24-48 hours)
    │   │   │   └── NoRefundStrategy.java             # 0% refund (<24 hours)
    │   │   └── validation/
    │   │       └── BookingValidationUtil.java        # Centralized booking validation
    │   └── resources/
    │       ├── application.yml                       # Default profile (H2 + embedded Redis)
    │       ├── application-docker.yml                # Docker profile (PostgreSQL + Redis)
    │       ├── data.sql                              # Seed data (H2 syntax)
    │       └── data-docker.sql                       # Seed data (PostgreSQL syntax)
    └── test/
        └── java/com/moviebooking/service/
            └── BookingServiceTest.java               # 42 unit tests
```
