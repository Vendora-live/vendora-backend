# vendora-backend — Guide

Spring Boot 3.5, Java 21, PostgreSQL 16 (JPA `ddl-auto=update`), Redis 7, Stripe, Spring Security + JWT + OAuth2 (Google, GitHub), TOTP 2FA, Resend email, Springdoc (`/swagger-ui.html`).
Workspace rules (TDD, git, Karpathy principles): `../CLAUDE.md`. Roadmap: `../PLAN.md`.

## Commands
- Unit tests: `./mvnw test -Dspring.profiles.active=test`
- Integration tests (Testcontainers, needs Docker running): `./mvnw test -Dtest="**/*IntegrationTest"`
- Run locally: `./mvnw spring-boot:run` (env vars below must be set)

## Package layout (`com.vendora`)
```
config/        SecurityConfig, CORSConfig, RedisConfig, TotpConfig
controllers/   IRestXxx interface + impl/RestXxxControllerImpl
dto/request    DtoXxxRequest      dto/response  DtoXxx extends BaseDto (id, createdAt, updatedAt)
entities/      JPA entities extend BaseEntity
enums/  exception/ (MessageType)  handler/ (GlobalExceptionHandler)
mapper/        manual / ModelMapper
repositories/  scheduler/  security/ (JWT filter, OAuth2 handlers, rate-limit filters)
services/      IXxxService + impl/XxxServiceImpl
utils/         PagerUtil, TokenUtil
```

## Adding an endpoint
1. Write the test first (service unit test, or integration test under `src/test/.../integration`).
2. `DtoXxxRequest` / `DtoXxx`, method on `IXxxService`, implement in `XxxServiceImpl`.
3. Method on `IRestXxxController` with `@PreAuthorize`, implement in `RestXxxControllerImpl`.
4. Security rule in `SecurityConfig` if needed. **Always check resource ownership** (user may only touch their own orders/payments/addresses).

## Key entities
User (`RoleType` INDIVIDUAL/CORPORATE/ADMIN, TOTP fields) · Store (owned by CORPORATE user) · Product (images, Category, Store) · Order (master ↔ subOrders via `parentOrder`, one sub-order per store) · OrderItem · Payment (`checkoutSessionId`, `paymentIntentId`) · Shipment (per sub-order) · RefundRequest (item-level) · Review (`Sentiment` AI-classified) · StoreReview · Coupon · ProductQuestion · Wishlist · Cart/CartItem (Redis-cached).

## Order status flow
```
PENDING → PAID → PARTIALLY_SHIPPED → SHIPPED
                                   → PARTIALLY_DELIVERED → DELIVERED
                                                         → PARTIALLY_REFUNDED → REFUNDED
                                   → CANCELLED
```
Master status is computed from sub-orders in `OrderServiceImpl.updateMasterOrderStatus()`. Sub-order DELIVERED sets `deliveredAt`.

## Refunds
Request (PENDING) within 7 days of `deliveredAt` → seller approves → Stripe partial refund with `paymentIntentId` → REFUNDED; or REJECTED with `rejectionReason`. Sub-order status cascades to master.

## Auth
- Web: JWT access (15 min) + refresh (7 days) as HttpOnly cookies, domain `COOKIE_DOMAIN`. OAuth2 redirect `${APP_BACKEND_URL}/login/oauth2/code/{provider}`.
- Mobile: `/api/auth/mobile/{login,refresh,logout,verify-totp}`, tokens in the body. `JwtAuthFilter` reads `Authorization: Bearer` first, then the cookie.
- 2FA: login returns `requiresTwoFactor` + `twoFactorPendingToken`; setup under `/api/users/2fa`. Gap: OAuth logins skip 2FA.
- Mail: `EmailSender` = `ResendEmailSender` by default (`!dev`), `SmtpEmailSender` under profile `dev` (Mailpit, UI :8025). Register on an inactive LOCAL email only re-sends verification (never overwrites); reset-password activates it; `POST /api/auth/resend-verification` always answers 200.

## Payments (Stripe)
- Web: `POST /api/payments/create` → Checkout Session URL. Mobile: `POST /api/payments/payment-intent?orderId=` → `clientSecret`.
- Webhook `/api/payments/webhook`: `checkout.session.completed`, `checkout.session.expired`, `payment_intent.succeeded`.

## Notifications
SSE via `SseEmitterService` (in-memory, one emitter per user, single instance only). No push yet.

## Environment variables
`DB_URL, DB_USERNAME, DB_PASS, JWT_SECRET, MAIL_*, STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET_KEY, GOOGLE_CLIENT_ID/SECRET, GITHUB_CLIENT_ID/SECRET, AI_AGENT_URL, APP_CORS_ALLOWED_ORIGINS, APP_FRONTEND_URL, APP_BACKEND_URL, COOKIE_DOMAIN, REDIS_HOST, REDIS_PORT, REDIS_PASSWORD`

## Gotchas
- `GlobalExceptionHandler` maps every `BaseException` to 400 (planned: ProblemDetail with proper codes).
- Error bodies carry `exception.errorKey` = the `MessageType` enum name (`VALIDATION_ERROR` for bean validation); clients map on it, not on the duplicated numeric codes. `handler.Exception` shadows `java.lang.Exception` in that package.
- No `JOIN FETCH` / `@EntityGraph` yet — watch for N+1 on order and product lists.
- Test properties under `src/test/resources` hold dummy values only; keep it that way.
- Redis is optional at runtime: cart cache is cache-aside and rate-limit filters fail open on `DataAccessException`. New Redis calls must do the same.
- `createPaymentIntent` is idempotent: a PENDING payment's open `pi_` intent is reused; `succeeded`/`processing` → PAYMENT_ALREADY_COMPLETED; `canceled` → new intent. Tests mock Stripe statics with `mockStatic(PaymentIntent.class)`.
- `/error` must stay `permitAll`, otherwise every unhandled exception reaches clients as an empty 401.
- Public GETs (SecurityConfig): products, stores, `/api/reviews/product/**`, questions, store-reviews, `/api/shipments/track/*` (slim `DtoShipmentTracking`, no address/orderId). Refund approve/reject require the caller to own `storeId`.
- CI (`.github/workflows/ci-cd.yml`) runs on push to `main` and deploys over SSH after tests.

## Architecture direction (Phase 5)
Domain events (Observer) → State (order transitions) → Strategy (payment, coupon, storage) → Adapter/Facade (Stripe, checkout) → Template Method (CSV import) → Transactional Outbox + RabbitMQ → notification-service. Patterns only where they remove real complexity.
