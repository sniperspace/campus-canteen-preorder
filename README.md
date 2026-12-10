# Campus Bites — Online Campus Canteen Pre-Ordering System

A Java / Spring Boot web app that lets students pre-order canteen food, pick a pickup slot,
pay from a campus wallet and collect with a short **pickup code**. Kitchen staff get a live
queue; the canteen manager gets a daily dashboard.

Built for a college project, but the business rules are the real thing: slot capacity,
atomic stock decrement, server-side pricing, idempotent ordering and role-based access.

---

## Quick start (nothing to install except Java 17+)

```bash
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

Open <http://localhost:8080>. The demo data seeds itself on first run.

| Role | Email | Password |
|---|---|---|
| Student | `student@campus.edu` | `student123` |
| Kitchen staff | `kitchen@campus.edu` | `kitchen123` |
| Admin | `admin@campus.edu` | `admin123` |

Run the tests:

```bash
./mvnw test        # 9 tests, all green
```

Build a runnable jar:

```bash
./mvnw clean package && java -jar target/canteen-preorder-0.0.1-SNAPSHOT.jar
```

---

## Requirement mapping (project specification)

| Requirement | Where it lives | Status |
|---|---|---|
| 1. User registration and login | `AuthController`, `AuthService`, PBKDF2 hashing | Done |
| 2. Frontend in HTML and CSS | `src/main/resources/static/index.html` | Done |
| 3. Backend processing in Java | `service/` package (Spring MVC) | Done |
| 4. MySQL + JDBC | `application-mysql.properties`, `jdbc/MenuJdbcDao` (plain SQL via `JdbcTemplate`) | Done (SQL layer), H2 used for the free hosted demo |
| 5. Insert / Update / Delete / **Search** | `MenuJdbcDao` (insert, updatePriceAndStock, delete, search) | Done |
| 6. Form validation | Bean Validation on DTOs + HTML5 constraints | Done |
| 7. Admin and user modules | Roles STUDENT / STAFF / ADMIN | Done |
| Servlets | `servlet/MenuSearchServlet` (`@WebServlet`) | Done |
| Tomcat | Embedded by Spring Boot, starts on port 8080 | Done |
| JSP | Not used (single-page front end) | Not implemented |

### Run against MySQL instead of H2

```bash
# 1. start MySQL and create the database
mysql -u root -p -e "CREATE DATABASE canteen CHARACTER SET utf8mb4;"

# 2. run with the mysql profile (password comes from the environment, never committed)
export MYSQL_PASSWORD=yourpassword        # Windows: set MYSQL_PASSWORD=yourpassword
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Tables are created automatically by Hibernate's `ddl-auto=update`.

### JDBC + Servlet demos (plain SQL, no ORM)

```bash
curl "http://localhost:8080/api/menu/search?q=dosa"    # JDBC search via Spring
curl "http://localhost:8080/servlet/menu?q=coffee"     # plain HttpServlet + JDBC
```

## What the app does

**Student**
- Browse the menu by category, veg filter, live stock counter
- Add to cart, choose a pickup slot (with remaining capacity), pay by wallet or cash
- Get an order with a 4-character pickup code
- Track status: `PLACED → PREPARING → READY → COMPLETED`
- Cancel before the kitchen starts; money and stock come back
- Top up a wallet (mocked gateway)

**Kitchen staff**
- Queue of pending orders, oldest first
- One button per order to move it to the next legal status
- Sees the student's note ("less spicy") and the pickup code

**Admin**
- Orders today, revenue today, active orders
- Edit stock and live/offline per item
- Slot load bars and top-selling items

---

## The five rules that make this a real system

| # | Rule | Where |
|---|---|---|
| 1 | **Slot capacity** — booking is a conditional update `WHERE bookedCount < capacity`; 0 rows updated ⇒ `409 SLOT_FULL` | `TimeSlotRepository.book`, `OrderService.assertSlotOpen` |
| 2 | **Atomic stock** — `UPDATE ... SET stock = stock - :q WHERE stock >= :q`; 0 rows ⇒ `409 OUT_OF_STOCK`. Restored exactly once on cancel | `MenuItemRepository.reserveStock` |
| 3 | **Server-side pricing** — the client sends only `menuItemId` + `qty`; totals come from DB prices and are snapshotted onto the order line | `OrderService.placeOrder` |
| 4 | **Idempotent orders** — `Idempotency-Key` header; a retry returns the original order instead of charging twice | `OrderService.placeOrder` + unique `(user_id, idempotency_key)` |
| 5 | **Ownership + roles** — a student can only read/cancel their own order; `/api/staff/**` and `/api/admin/**` require STAFF/ADMIN | `AuthContext.requireRole`, `OrderController.one` |

Plus: order status is an enum with an **explicit transition table** — illegal jumps are rejected
with `409 BAD_TRANSITION`.

---

## Architecture

```
Browser (static HTML + fetch)
        │  Bearer token
        ▼
┌──────────────────────── Spring Boot ────────────────────────┐
│ Controller  → validation, role checks        (thin)         │
│ Service     → business rules, @Transactional (all logic)     │
│ Repository  → Spring Data JPA                                │
│ Entity      → JPA mapping, price snapshots                   │
└──────────────────────────────────────────────────────────────┘
        ▼
   H2 file database (data/canteen.mv.db)
```

- **Auth**: HMAC-SHA256 signed bearer token (`userId:role:expiry.signature`), so the client
  cannot edit its own role. Passwords are PBKDF2-HMAC-SHA256 with a per-user salt.
- **Money**: `BigDecimal(10,2)` everywhere, never `double`.
- **No CSRF/session complexity**: the API is stateless.

### Package layout

```
com.campus.canteen
├─ domain/     AppUser, Category, MenuItem, TimeSlot, FoodOrder, OrderItem, WalletTxn, enums
├─ repo/       Spring Data JPA interfaces (+ atomic conditional updates)
├─ service/    AuthService, MenuService, OrderService, SlotClock
├─ web/        Auth/Menu/Order/Staff/Wallet controllers, Dtos, ApiExceptionHandler
├─ security/   TokenService, AuthFilter, AuthContext, PasswordHasher, ApiException
└─ config/     DataSeeder, WebConfig
```

---

## API

| Method | Path | Who | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a student account |
| POST | `/api/auth/login` | public | Get a token |
| GET | `/api/auth/me` | any | Current user |
| GET | `/api/menu` | public | Menu (`?categoryId=&veg=&onlyAvailable=`) |
| GET | `/api/menu/search?q=` | public | **JDBC** text search over name/description |
| GET | `/servlet/menu?q=` | public | Plain **HttpServlet** returning JDBC results as JSON |
| GET | `/api/categories` | public | Categories |
| GET | `/api/slots` | public | Pickup slots with remaining capacity |
| POST | `/api/orders` | student | Place an order (send `Idempotency-Key`) |
| GET | `/api/orders/mine` | student | My orders |
| GET | `/api/orders/{id}` | owner/staff | One order |
| POST | `/api/orders/{id}/cancel` | owner/staff | Cancel + refund |
| PATCH | `/api/orders/{id}/status` | staff/admin | Advance status |
| GET | `/api/staff/queue` | staff/admin | Kitchen queue |
| GET | `/api/staff/report/today` | staff/admin | Daily report |
| GET/POST | `/api/wallet`, `/api/wallet/topup` | student | Balance, top-up |
| POST/PUT/PATCH/DELETE | `/api/admin/menu…` | staff/admin | Menu & stock management |

Errors are uniform:

```json
{ "timestamp": "...", "status": 409, "code": "OUT_OF_STOCK",
  "message": "Only 2 x Samosa left, please reduce the quantity", "path": "/api/orders" }
```

---

## Demo script (5 minutes)

1. Log in as `student@campus.edu` → menu loads with stock counts.
2. Add 2 items → cart shows the server-calculated total.
3. Pick a slot → place order → **pickup code** appears.
4. Log in as `kitchen@campus.edu` in another tab → order in queue → Prepping → Ready.
5. Back as student → status updated; try to cancel → blocked with a clear message.
6. Place another order and cancel it → wallet refunded and stock restored (show the number).
7. Log in as `admin@campus.edu` → revenue, slot load, stock editing.

Talking points: transactional stock decrement, why prices are not sent by the client,
what `@Transactional` prevents, why the token is signed.

---

## Not included (deliberately mocked)

- Real payment gateway (wallet top-up is a mock endpoint)
- Email/SMS notifications
- Per-day slot instances and a staff slot editor

These are listed as future scope in the project report.
