# ONLINE CAMPUS CANTEEN PRE-ORDERING SYSTEM

### "Campus Bites"

**A Project Report submitted in partial fulfilment of the requirements for the award of the degree**

| | |
|---|---|
| **Submitted by** | _Your Name_ |
| **Roll Number** | _Your Roll No._ |
| **Course / Semester** | _B.Tech CSE / Semester _ |
| **Guide** | _Faculty Name_ |
| **Department** | _Department of Computer Science & Engineering_ |
| **Institution** | _Your College Name_ |
| **Academic Year** | 2026–27 |

**Live demo:** https://github.com/sniperspace/campus-canteen-preorder

---

## ABSTRACT

Campus canteens in most colleges operate on a walk-in, pay-at-counter model. The result is a
predictable daily problem: students arrive in a short lunch break, queue for 15–25 minutes,
and often leave without eating. The canteen staff, in turn, cannot estimate demand and end up
with wasted food or shortages.

This project presents **Campus Bites**, an online canteen pre-ordering system built in Java
with Spring Boot and a relational database. Students browse the live menu, place an order,
select a **pickup time slot** and pay from a digital **campus wallet**. The kitchen receives the
order instantly on a queue screen and moves it through `PLACED → PREPARING → READY → COMPLETED`.
Each order carries a short **pickup code**, so collection takes seconds instead of a queue.

The distinguishing feature of the system is not the screens but the **correctness rules** it
enforces at the database level: slot capacity is limited with a conditional update, stock is
decremented atomically inside a single transaction, prices are always recalculated on the
server, order submission is **idempotent**, and access to an order is restricted to its owner
or to canteen staff. These rules were validated by an automated test suite of nine tests, all
of which pass.

---

## 1. INTRODUCTION

### 1.1 Problem statement

A typical college canteen serves several hundred students within a 60–90 minute break. Because
ordering is entirely manual, three problems repeat every day:

1. **Congestion** — ordering, payment and collection all happen in the same place at the same time.
2. **Unpredictable demand** — the kitchen learns how many plates are needed only when the queue forms.
3. **No advance ordering** — a class that ends late means no lunch.

### 1.2 Motivation

A pre-ordering system shifts the queue from the counter to the internet. If the order is placed
beforehand, the kitchen can batch-cook, the student spends 10 seconds at collection, and demand
becomes visible as data.

### 1.3 Existing system

| Aspect | Existing manual system |
|---|---|
| Ordering | Verbal, at the counter |
| Payment | Cash or UPI at the counter |
| Waiting | 15–25 minutes in peak hours |
| Demand data | None |
| Stock tracking | Manual, error-prone |
| Order history | None |

### 1.4 Proposed system

A web application in which a student orders before break, receives a pickup slot and a pickup
code, and collects without standing in line. The canteen gets a live kitchen queue and a
daily dashboard of orders, revenue and slot load.

---

## 2. OBJECTIVES

1. Allow a student to pre-order canteen food from any device with a browser.
2. Distribute demand across time using **pickup slots** with a fixed capacity.
3. Eliminate overselling of items by tracking stock transactionally.
4. Provide a kitchen screen that shows pending orders in the correct order.
5. Provide the canteen administrator with a daily report of orders, revenue and stock.
6. Implement authentication and role-based authorisation suitable for a multi-user system.

---

## 3. SCOPE AND LIMITATIONS

### 3.1 Scope

- Three roles: **STUDENT**, **KITCHEN STAFF**, **ADMIN**
- Menu browsing with category and vegetarian filters
- Cart, pickup-slot selection, wallet or cash payment
- Order lifecycle with a fixed, enforceed status transition table
- Cancellation with automatic refund and stock restoration
- Kitchen queue and status updates
- Administrative stock and availability control, daily report

### 3.2 Limitations (stated explicitly)

- **Payment gateway is mocked.** Wallet top-up credits the balance directly; no real UPI
  integration. `Payment` and `WalletTxn` tables are already in place for a future integration.
- **Email/SMS notifications are not implemented.**
- The demo runs on an embedded H2 database; a production deployment would use PostgreSQL.
- Slots are recurring daily windows; a per-date slot calendar for the next 7 days is future scope.

---

## 4. SYSTEM REQUIREMENTS

### 4.1 Hardware

| Component | Minimum |
|---|---|
| Processor | Dual-core 1.6 GHz |
| RAM | 2 GB (client), 512 MB (server container) |
| Disk | 200 MB for the application and database |
| Network | Internet connection for online deployment |

### 4.2 Software

| Component | Version |
|---|---|
| Operating system | Windows / Linux / macOS |
| JDK | Java 21 (LTS) |
| Framework | Spring Boot 4.2 |
| Database | H2 2.x (development and demo) |
| Build tool | Maven (via Maven Wrapper) |
| Browser | Chrome / Edge / Firefox |
| Version control | Git + GitHub |
| Testing | JUnit 5, AssertJ, Spring Boot Test |
| Deployment | Docker, Render |

---

## 5. TECHNOLOGY STACK

| Layer | Technology | Reason for choice |
|---|---|---|
| Language | Java 21 | Platform independence, strong typing, standard in enterprise backends |
| Framework | Spring Boot 4.2 | Auto-configuration, embedded server, dependency injection |
| Persistence | Spring Data JPA + Hibernate **and** plain JDBC (`JdbcTemplate`) | ORM for the domain model, explicit SQL for search and reporting (JDBC requirement) |
| Database | **MySQL 8** (production) / H2 file mode (demo) | MySQL over the JDBC driver; H2 keeps the hosted demo self-contained |
| Web layer | Spring MVC REST controllers | Clean separation of HTTP concerns from business logic |
| Front end | HTML5, CSS3, vanilla JavaScript (`fetch`) | No build step, no framework overhead, one deployable unit |
| Security | HMAC-SHA256 signed bearer tokens, PBKDF2 password hashing | Stateless authentication, no plain-text passwords |
| Testing | JUnit 5 + AssertJ | Automated verification of business rules |
| Containerisation | Docker | Identical environment locally and on the host |
| CI | GitHub Actions | Automatic build and test on every push |

---

## 6. SYSTEM ARCHITECTURE

### 6.1 Layered architecture

```
        Browser (HTML + JS, fetch)
                 │  Authorization: Bearer <token>
                 ▼
┌────────────────────────────────────────────────────────────┐
│                     Spring Boot application                │
│                                                            │
│  Controller layer   → HTTP mapping, validation, role check │
│  Service layer      → business rules, @Transactional      │
│  Repository layer   → Spring Data JPA, conditional UPDATE  │
│  Domain layer       → entities, enums, snapshots          │
└────────────────────────────────────────────────────────────┘
                 ▼
        H2 database (file: data/canteen.mv.db)
```

**Design rule:** controllers never touch repositories directly, entities never call services,
and no business rule lives in a controller. Every rule that matters is inside `OrderService`
and runs inside a single database transaction.

### 6.2 Request flow for placing an order

1. Browser sends `POST /api/orders` with a bearer token and an `Idempotency-Key`.
2. `AuthFilter` validates the token and loads the user into a per-request `AuthContext`.
3. `OrderController` validates the request body and converts DTOs to service calls.
4. `OrderService.placeOrder()` opens a transaction and:
   checks for a duplicate idempotency key → validates the slot → recalculates the total from
   database prices → reserves stock with a conditional update → reserves slot capacity →
   debits the wallet → saves the order with snapshot line items.
5. Any failure throws `ApiException`; the transaction rolls back and a JSON error is returned.

---

## 7. DATABASE DESIGN

### 7.1 Entity–relationship overview

```
AppUser (1) ────< FoodOrder (M) >──── TimeSlot (1)
                     │
                     └──< OrderItem (M)

AppUser (1) ────< WalletTxn (M)

Category (1) ────< MenuItem (M)
OrderItem.menuItemId  ──(reference, not FK enforced, items may be retired)
```

### 7.2 Table design

**app_user**

| Column | Type | Constraint |
|---|---|---|
| id | BIGINT | PK, auto-increment |
| name | VARCHAR(80) | not null |
| email | VARCHAR(120) | not null, **unique** |
| password_hash | VARCHAR(100) | not null, PBKDF2 |
| role | VARCHAR(16) | STUDENT / STAFF / ADMIN |
| wallet_balance | DECIMAL(10,2) | not null |
| created_at | TIMESTAMP | not null |

**menu_item**

| Column | Type | Constraint |
|---|---|---|
| id | BIGINT | PK |
| name | VARCHAR(80) | not null |
| description | VARCHAR(200) | |
| price | DECIMAL(10,2) | not null |
| category_id | BIGINT | FK → category |
| available | BOOLEAN | not null |
| stock_count | INT | not null |
| veg | BOOLEAN | not null |
| version | BIGINT | optimistic locking |

**time_slot**

| Column | Type | Constraint |
|---|---|---|
| id | BIGINT | PK |
| label | VARCHAR(30) | not null, unique |
| start_time / end_time | TIME | not null |
| capacity | INT | not null |
| booked_count | INT | not null |

**food_order**

| Column | Type | Constraint |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → app_user |
| slot_id | BIGINT | FK → time_slot |
| status | VARCHAR(16) | PLACED / PREPARING / READY / COMPLETED / CANCELLED |
| payment_method | VARCHAR(16) | WALLET / CASH |
| total_amount | DECIMAL(10,2) | not null |
| pickup_code | VARCHAR(8) | not null |
| idempotency_key | VARCHAR(60) | **unique with user_id** |
| notes | VARCHAR(200) | |
| created_at / ready_at | TIMESTAMP | |
| index | | `(status, created_at)` for the kitchen queue |

**order_item** — stores **snapshots** of the item name and unit price at the moment of ordering,
so a later price change cannot rewrite an old bill.

| Column | Type | Note |
|---|---|---|
| id | BIGINT | PK |
| order_id | BIGINT | FK → food_order |
| menu_item_id | BIGINT | reference |
| name_snapshot | VARCHAR(80) | price/name frozen at order time |
| unit_price_snapshot | DECIMAL(10,2) | |
| quantity | INT | |
| line_total | DECIMAL(10,2) | |

**wallet_txn** — an audit trail of every TOPUP / DEBIT / REFUND with the resulting balance.

---

## 8. MODULE DESCRIPTION

### 8.0 Java Servlet and JDBC layers

Two layers exist specifically to meet the project specification:

- **`MenuSearchServlet`** (`@WebServlet("/servlet/menu")`) — a plain Jakarta Servlet written
  directly against the servlet API: `doGet()`, `request.getParameter()`, an explicit status
  code and a JSON body assembled by hand. It performs the search through JDBC.
- **`MenuJdbcDao`** — data access using explicit SQL statements (`PreparedStatement` via
  Spring's `JdbcTemplate`) rather than the ORM: `insert`, `updatePriceAndStock`,
  `setAvailability`, `delete` and a `search` that is a real SQL `WHERE ... LIKE` query with
  bound parameters (so it is safe from SQL injection).

The application runs on MySQL when started with `-Dspring-boot.run.profiles=mysql`, using
`spring.datasource.url=jdbc:mysql://localhost:3306/canteen`. H2 is kept for the free hosted
demo, where no MySQL server is available.

### 8.1 Authentication module
Registration with email uniqueness, PBKDF2-HMAC-SHA256 password hashing with a per-user salt,
login issuing an HMAC-signed token of the form `base64(userId:role:expiry).signature`. Because
the payload is signed, a student cannot edit the token to claim the ADMIN role.

### 8.2 Menu module
Categories and items, filtered by category and vegetarian preference, with live stock counts.
Administrators can change price, stock and availability.

### 8.3 Slot module
Defines pickup windows (breakfast, lunch, snacks, dinner) each with a capacity. The remaining
capacity is calculated and shown before ordering. A booking closes a configurable number of
minutes before the slot starts.

### 8.4 Ordering module
Cart → slot → payment. The server recalculates every price, reserves stock atomically, enforces
slot capacity, debits the wallet and issues a four-character pickup code.

### 8.5 Kitchen module
Queue of orders in `PLACED`, `PREPARING`, `READY`, oldest first, each with the student's name,
pickup code and note ("less spicy"). One button advances the order to its next legal status.

### 8.6 Administration and reporting module
Today's order count, revenue and active orders; stock editing; slot-load bars; top-selling items.

---

## 9. BUSINESS RULES IMPLEMENTED

These are the rules that separate this system from a simple CRUD application. Each is covered by
an automated test.

| # | Rule | Implementation |
|---|---|---|
| 1 | **Slot capacity** — no more orders than the slot can handle | `UPDATE time_slot SET booked_count = booked_count + 1 WHERE id = ? AND booked_count < capacity`; zero rows updated ⇒ `409 SLOT_FULL` |
| 2 | **Atomic stock** — no overselling | `UPDATE menu_item SET stock_count = stock_count - ? WHERE id = ? AND stock_count >= ?`; zero rows ⇒ `409 OUT_OF_STOCK`, transaction rolls back |
| 3 | **Server-side pricing** | The request carries only `menuItemId` and `quantity`; totals are computed from database prices and snapshotted onto the order |
| 4 | **Idempotent ordering** | The client sends an `Idempotency-Key`; a repeated submission returns the original order instead of charging again. Enforced by a unique `(user_id, idempotency_key)` constraint |
| 5 | **Ownership and role checks** | A student can read or cancel only their own order; `/api/staff/**` and `/api/admin/**` require the STAFF or ADMIN role |

### 9.1 Order state machine

```
PLACED ──start──▶ PREPARING ──ready──▶ READY ──collected──▶ COMPLETED
   │                  │
   │                  └──────────────▶ (cancellation blocked once READY)
   └──cancel (before the slot cutoff)──▶ CANCELLED
                    → stock restored, slot released, wallet refunded
```

Any other transition is rejected with `409 BAD_TRANSITION`. This prevents states such as
`COMPLETED → PREPARING`, which a client could otherwise attempt directly.

---

## 10. API SUMMARY

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Create a student account |
| POST | `/api/auth/login` | Public | Obtain a bearer token |
| GET | `/api/auth/me` | Any role | Current user |
| GET | `/api/menu` | Public | Menu with optional filters |
| GET | `/api/categories` | Public | Category list |
| GET | `/api/menu/search?q=` | Public | **JDBC** text search (`MenuJdbcDao`) |
| GET | `/servlet/menu?q=` | Public | Plain **HttpServlet** + JDBC, JSON written by hand |
| GET | `/api/slots` | Public | Slots with remaining capacity |
| POST | `/api/orders` | Student | Place an order |
| GET | `/api/orders/mine` | Student | Order history |
| GET | `/api/orders/{id}` | Owner / staff | Single order |
| POST | `/api/orders/{id}/cancel` | Owner / staff | Cancel and refund |
| PATCH | `/api/orders/{id}/status` | Staff / admin | Advance status |
| GET | `/api/staff/queue` | Staff / admin | Kitchen queue |
| GET | `/api/staff/report/today` | Staff / admin | Daily report |
| GET / POST | `/api/wallet`, `/api/wallet/topup` | Student | Balance and top-up |
| POST/PUT/PATCH/DELETE | `/api/admin/menu…` | Staff / admin | Menu management |

All errors share one JSON shape, which simplifies the front end considerably:

```json
{ "timestamp": "2026-12-10T17:18:24Z", "status": 409,
  "code": "OUT_OF_STOCK",
  "message": "Only 2 x Samosa left, please reduce the quantity",
  "path": "/api/orders" }
```

---

## 11. SECURITY MEASURES

1. **Password storage** — PBKDF2-HMAC-SHA256, 120,000 iterations, 16-byte random salt per user.
   Passwords are never stored or logged in plain text.
2. **Signed tokens** — the token payload is signed with HMAC-SHA256; tampering invalidates it.
   Tokens expire after a configurable period (default 12 hours).
3. **Role-based authorisation** — enforced on the server, not by hiding buttons in the browser.
4. **Ownership checks** — `GET /api/orders/{id}` verifies that the requesting user owns the order.
5. **Input validation** — Bean Validation on every request body; quantities limited to 1–10 and
   15 distinct items, so a single order cannot exhaust the canteen.
6. **Structured error handling** — stack traces are logged, never returned to the client.

---

## 12. TESTING

Nine automated tests run with `./mvnw test`; all pass.

| # | Test | Expected behaviour | Result |
|---|---|---|---|
| 1 | `placesOrderAndDebitsWallet` | Total computed, wallet debited, stock reduced, pickup code issued | Pass |
| 2 | `rejectsWhenStockIsInsufficient_andLeavesNoOrder` | `OUT_OF_STOCK`, no order created, stock and wallet unchanged | Pass |
| 3 | `rejectsWhenSlotIsFull` | Third booking into a capacity-2 slot is rejected | Pass |
| 4 | `sameIdempotencyKeyReturnsTheSameOrder` | Same order returned, charged only once | Pass |
| 5 | `rejectsOtherStudentsOrder` | Cancel of another user's order is refused | Pass |
| 6 | `cancelRestoresStockAndRefundsWalletOnce` | Stock and money restored; a second cancel is refused | Pass |
| 7 | `illegalStatusJumpIsRejected` | `PLACED → READY` refused; legal steps allowed | Pass |
| 8 | `walletChargeHappensAtTheDatabasePrice…` | Charged the stored price, ignoring any client value | Pass |
| 9 | `contextLoads` | Application context and schema start successfully | Pass |

Manual end-to-end verification was also performed through the user interface and the REST API:
order placement, wallet debit, kitchen status progression, cancellation with refund, and
rejection of over-ordering.

---

## 13. SCREENSHOTS

**Student order history — status badges and pickup codes**

![Student orders](screens/student-orders.png)

**Administrator dashboard — revenue, stock control, slot load, top items**

![Admin dashboard](screens/admin-dashboard.png)

---

## 14. DEPLOYMENT

The application is packaged as a single executable JAR (`canteen-preorder-0.0.1-SNAPSHOT.jar`)
and also as a Docker image.

- **Local:** `./mvnw spring-boot:run` → http://localhost:8080
- **Online:** the repository contains a `Dockerfile` and a `render.yaml` blueprint. Render builds
  the image and runs it on a free web service. The container reads the `PORT` environment
  variable, so no code change is required between environments.
- **CI:** GitHub Actions runs `./mvnw verify` on every push.

---

## 15. RESULTS AND CONCLUSION

The system meets all six stated objectives. A student can complete an order in under a minute;
the kitchen receives it immediately with a pickup code; the administrator sees revenue, stock and
slot load in one screen.

The most valuable outcome was not the interface but the enforcement of consistency rules in the
data layer. During development, a test that decremented stock through a bulk `UPDATE` revealed
that the JPA persistence context returns a stale value unless it is refreshed — a real example of
why inventory logic belongs inside a transaction with explicit database conditions rather than in
application code.

The project demonstrates a complete, deployable three-tier Java application, covering
authentication, authorisation, transactional consistency, REST API design, responsive front-end
development, automated testing, containerisation and cloud deployment.

---

## 16. FUTURE SCOPE

1. **PostgreSQL** with a managed host for persistent, concurrent data.
2. **Real payment gateway** (Razorpay/UPI) using the existing `WalletTxn` ledger.
3. **Notifications** — order ready alerts via push or SMS.
4. **Slot calendar for multiple days** with per-date capacities and canteen holidays.
5. **Analytics** — weekly demand forecasting so the kitchen can plan quantities.
6. **Native mobile client** consuming the same REST API.
7. **QR-code collection** — scan the pickup code at the counter instead of reading it aloud.

---

## 17. REFERENCES

1. Spring Boot Reference Documentation — https://docs.spring.io/spring-boot/
2. Spring Data JPA Reference — https://docs.spring.io/spring-data/jpa/reference/
3. Jakarta Persistence (JPA) 3.1 Specification
4. H2 Database Engine Documentation — https://h2database.com/html/main.html
5. OWASP Password Storage Cheat Sheet — https://cheatsheetseries.owasp.org/
6. RFC 2104 — HMAC: Keyed-Hashing for Message Authentication
7. Martin Fowler, *Patterns of Enterprise Application Architecture* — layered architecture
8. Render Deployment Documentation — https://render.com/docs

---

_Project source code: https://github.com/sniperspace/campus-canteen-preorder_
