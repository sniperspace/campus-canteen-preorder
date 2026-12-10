# Online Campus Canteen Pre-Ordering System — Implementation Plan

Java / Spring Boot college project. Purpose of this doc: the exact build order, the data model,
the rules that earn marks in the viva, and how it actually gets deployed.

---

## 0. Deployment reality check (read first)

| Thing | Verdict |
|---|---|
| **Vercel for the Java backend** | **No.** Vercel's official runtimes are Node, Bun, Python, Rust, Go, Ruby, Wasm, Edge (Container runtime is beta). A Spring Boot JAR is a long-running process, serverless functions are not. |
| **GitHub** | Yes — repo, branches, PRs, GitHub Actions CI (`mvn -B verify`), and README screenshots. |
| **Where the app actually runs** | Render free web service (Docker or buildpack, auto-detects `pom.xml`) or Railway / Fly.io / Koyeb. All free tiers sleep on idle → first hit is slow, so warm it up 2 min before your demo. |
| **Vercel, if you still want it** | Only for a 1-page static "project showcase" site. Nice-to-have, not part of the app. |
| **Local machine** | JDK 25 ✔, Git ✔, Maven ✘ → use the **Maven Wrapper** (`mvnw`) so no global install is needed. |

Rule of thumb for the report: *GitHub = source of truth, Render = runtime, H2/Postgres = data.*

---

## 1. Stack (chosen for "Java project" credibility + least setup pain)

| Layer | Choice | Why |
|---|---|---|
| Language | Java 21–25 | LTS, matches your JDK |
| Framework | Spring Boot 3.5.x (Web, Data JPA, Validation, Security) | Industry standard, examiners know it |
| Auth | Spring Security + JWT (jjwt), BCrypt passwords | Shows real security, not `if(user.equals("admin"))` |
| DB | H2 file mode for dev/demo, PostgreSQL profile for deployed | Zero setup for the viva, real DB when hosted |
| API docs | springdoc-openapi → `/swagger-ui.html` | Great demo moment, free marks |
| Frontend | Plain HTML + Tailwind CDN + fetch() in `src/main/resources/static` | One deployable, no CORS pain. (Optional Track B: React/Vite if the panel wants a SPA.) |
| Tests | JUnit 5 + Mockito + `@SpringBootTest` on the 5 core rules | Section 6 |
| CI | GitHub Actions: build + test on push | Cheap, visible |

**Track B (only if your college demands desktop Java):** the domain model, services and rules below
stay identical; swap the controller layer for JavaFX/Swing screens. Do not do both — pick one in week 1.

---

## 2. Architecture

```
Browser (student / canteen admin / kitchen)
        │  fetch + JWT
        ▼
┌────────────────────────────── Spring Boot JAR ──────────────────────────────┐
│ Controller  → validates request, checks role          (thin, no logic)      │
│ Service     → business rules, @Transactional          ← ALL logic lives here│
│ Repository  → Spring Data JPA                         (interfaces only)     │
│ Entity      → JPA mapping + invariants                (no logic leak out)   │
└─────────────────────────────────────────────────────────────────────────────┘
        ▼
    H2 / PostgreSQL
```

Layering rule you can defend in the viva: *controllers never touch repositories, entities never
depend on services, no business rule inside a controller.*

---

## 3. Domain model (ER)

```
User(id, name, email UQ, passwordHash, role[STUDENT|CANTEEN_ADMIN|KITCHEN], walletBalance, createdAt)
Category(id, name, displayOrder)
MenuItem(id, categoryId FK, name, description, price, imageUrl, stockCount,
         available BOOL, prepMinutes, veg BOOL)
TimeSlot(id, startTime, endTime, capacity, bookedCount)          // 12:00–12:15, ...
Order(id, userId FK, slotId FK, status, totalAmount, pickupCode,
      placedAt, readyAt, notes, paymentRef)
OrderItem(id, orderId FK, menuItemId FK, nameSnapshot, unitPriceSnapshot, qty, lineTotal)
Payment(id, orderId FK, amount, method[WALLET|UPI_MOCK|CASH], status, txnRef, paidAt)
WalletTxn(id, userId FK, type[TOPUP|DEBIT|REFUND], amount, balanceAfter, ref, createdAt)
Notification(id, userId FK, orderId, channel, message, sentAt)   // stub / log only
```

**Design choices worth explaining out loud:**

- `nameSnapshot` + `unitPriceSnapshot` on `OrderItem` — if the admin raises a price tomorrow, old
  bills must not change. This is a real-world correctness point examiners like.
- Order status is an **enum + explicit transition table**, not a free string.
- `pickupCode` (4–6 chars, unique per day) is what the kitchen calls out — avoids name confusion.
- Money = `BigDecimal(10,2)`, never `double`. Say this in the viva.

Order state machine:

```
PLACED ──pay ok──▶ PAID ──kitchen accept──▶ PREPARING ──▶ READY ──collected──▶ COMPLETED
   │                 │                          │            │
   └──cancel(>30m)──▶CANCELLED                 └────────────┴──▶ REFUNDED  (wallet credit back + stock back)
```

---

## 4. The rules that make it a real project (not a CRUD demo)

Implement these five; each is a test case and a viva talking point.

1. **Slot capacity.** `bookedCount < capacity` or reject with `409 SLOT_FULL`. Allocate inside the
   transaction, not in the UI.
2. **Stock decrement is atomic + reversible.** `UPDATE menu_item SET stock = stock - :q WHERE id = :id
   AND stock >= :q` (or `@Version` optimistic lock) → 0 rows affected means `409 OUT_OF_STOCK`.
   Cancel/refund restores stock exactly once (guard with the status transition).
3. **Price is computed server-side.** Client sends `{menuItemId, qty}` only. A client-sent price is
   ignored — this is the classic "student tampering with the request" exam question.
4. **Idempotent order placement.** Client sends `Idempotency-Key` header; duplicate submits return
   the same order instead of charging twice.
5. **Role-based access.** A student can only read their own orders (`GET /orders/{id}` must check
   `order.userId == jwt.userId` or role == admin). Returning someone else's order = the "security
   flaw" question in the viva.

Bonus (one evening of work, big impression): **peak-hour fairness** — per-slot cap plus a "next
available slot" suggestion endpoint.

---

## 5. REST API (api prefix `/api`)

| Method | Path | Role | Note |
|---|---|---|---|
| POST | `/auth/register` | – | BCrypt hash, email unique |
| POST | `/auth/login` | – | returns JWT + role |
| GET | `/menu` | any | filters: `categoryId`, `veg`, `available`, `q` |
| GET | `/menu/{id}` | any | |
| POST/PUT/DELETE | `/admin/menu` | CANTEEN_ADMIN | CRUD + stock/availability toggle |
| GET | `/slots?date=` | any | capacity + remaining |
| POST | `/orders` | STUDENT | body: slotId, items[]; idempotent |
| GET | `/orders/mine` | STUDENT | paginated history |
| GET | `/orders/{id}` | owner/admin | ownership check |
| PATCH | `/orders/{id}/cancel` | owner | only while PLACED/PAID and >30 min before slot |
| GET | `/kitchen/queue` | KITCHEN | today's PREPARING/READY orders, oldest first |
| PATCH | `/orders/{id}/status` | KITCHEN | transition table enforced |
| POST | `/wallet/topup`, GET `/wallet` | STUDENT | mock gateway |
| GET | `/admin/reports/today` | ADMIN | orders, revenue, top items, slot load |
| GET | `/actuator/health`, `/swagger-ui.html` | – | demo + docs |

Consistent error envelope everywhere: `{ timestamp, status, code, message, path }`.

---

## 6. Repo layout

```
canteen-preorder/
├─ pom.xml / mvnw / mvnw.cmd
├─ Dockerfile                      # for Render
├─ .github/workflows/ci.yml        # mvn -B verify on push
├─ src/main/java/com/campus/canteen/
│   ├─ CanteenApplication.java
│   ├─ config/        SecurityConfig, JwtFilter, OpenApiConfig, DataSeeder
│   ├─ domain/        User, MenuItem, Category, TimeSlot, Order, OrderItem, Payment, WalletTxn + enums
│   ├─ repository/    *Repository (JpaRepository)
│   ├─ service/       AuthService, MenuService, OrderService, SlotService, WalletService, ReportService
│   ├─ web/           AuthController, MenuController, OrderController, KitchenController, AdminController, GlobalExceptionHandler
│   └─ web/dto/       *Request / *Response records
├─ src/main/resources/
│   ├─ application.yml            # dev: H2 file
│   ├─ application-prod.yml       # postgres url from env vars
│   └─ static/                    # index.html, login.html, menu.html, cart.html, kitchen.html, admin.html
├─ src/test/java/...              # OrderServiceTest, SlotCapacityTest, SecurityTest
└─ docs/  PROJECT-PLAN.md, API.md, REPORT-NOTES.md, screenshots/
```

---

## 7. Build order (7 milestones, ~1 week each, 2–3 people)

| # | Deliverable | Definition of done |
|---|---|---|
| M1 | Skeleton + Maven wrapper + H2 + JPA entities + seeder | App starts, `/actuator/health` = UP, ~10 menu items + 4 slots seeded |
| M2 | Auth + JWT + roles | register/login work in Postman; `/api/menu` needs no token; `/admin/menu` rejects STUDENT |
| M3 | Menu + slots read APIs + student menu page | Menu renders from DB with filters, images, veg badge |
| M4 | Order placement core | Slot capacity, stock, server-side pricing, pickup code, tests green |
| M5 | Kitchen queue + status machine | Kitchen page moves PLACED→PREPARING→READY→COMPLETED live |
| M6 | Wallet, cancel/refund, admin reports, Swagger | Refund restores stock + money exactly once |
| M7 | Dockerfile, Render deploy, README + screenshots + report | Public URL works; CI badge green |

**Split for a group of 3:** A = auth/security + deployment, B = menu/slots/admin, C = orders/kitchen/wallet.
Everyone writes their own tests; nobody edits someone else's service without a PR.

---

## 8. Demo script (5 minutes, rehearse it twice)

1. Open the public URL (warmed up), student logs in with a QR-shown email.
2. Filter menu → add 2 items → cart shows server-calculated total.
3. Pick the 12:15 slot — **show it going full** and the app offering 12:30.
4. Place order → note pickup code + wallet balance drop.
5. Second browser (or phone): kitchen dashboard → order appears → PREPARING → READY.
6. Back as student: status update, then cancel within the window → wallet refunded, stock restored.
7. Admin: today's report + slot load chart.
8. Swagger page + green CI + list of tests passing. That closes it.

---

## 9. Viva questions you must be able to answer

- Why JWT instead of server sessions? (stateless, mobile-friendly; cost: revocation needs a blocklist)
- Where is your business logic and why not in the controller?
- Two students buy the last plate at the same second — what happens? (optimistic lock / conditional UPDATE, 409)
- What stops a student from ordering 100 plates? (validation + stock rule + optional per-user cap)
- How do you handle a price change after an order? (snapshots)
- What is `@Transactional` and where would you lose data without it? (stock decrement + order insert must be one unit)
- How is the password stored, and why not MD5? (BCrypt + salt, work factor)
- What breaks at 500 concurrent users? (H2→Postgres, connection pool, index on `order(status, slot_id)`)

---

## 10. Honest risks

- **Free-tier cold starts** on Render (~30–50 s). Warm before the demo, or run locally.
- **Vercel is a dead end for Java** — do not spend a week there.
- **Scope creep:** online payments (Razorpay sandbox) and email/SMS notifications are the two things
  that eat a project alive. Keep `Payment` and `Notification` as mock/stub rows; say so in the report
  as "integration point, deliberately mocked".
- **H2 in memory** loses everything on restart → use file mode (`jdbc:h2:file:./data/canteen`).
