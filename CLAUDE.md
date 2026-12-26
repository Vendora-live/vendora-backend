# vendora-backend — Guide

Spring Boot 3.5, Java 21, PostgreSQL 16 (Flyway, JPA `ddl-auto=validate`), Redis 7, Stripe, Spring Security + JWT + OAuth2 (Google, GitHub), TOTP 2FA, Resend email, Springdoc (`/swagger-ui.html`).
Workspace rules (TDD, git, Karpathy principles): `../CLAUDE.md`. Roadmap: `../PLAN.md`.

## Commands
- Unit tests: `./mvnw test -Dspring.profiles.active=test`
- Integration tests (Testcontainers, needs Docker running): `./mvnw test -Dtest="**/*IntegrationTest"`
- E2E smoke test (real Docker image + Postgres/Redis/Mailpit + fake Stripe, needs Docker, takes minutes): `./mvnw verify -Pe2e`; backend log in `target/e2e/backend.log`
- Mail Lambda (own project, not part of the backend build): `./mvnw verify -f functions/notification-mail/pom.xml`
- Run locally: `./mvnw spring-boot:run` (env vars below must be set)
- `vendora-backend/.env` is loaded by spring-dotenv and wins over the root `.env`; stale values there override it silently.
- IDE/local with profile `dev` only (`SPRING_PROFILES_ACTIVE=dev`): `application-dev.properties` imports `../.env` and defaults `DB_URL` to `localhost:5432/vendora_db`; mail goes to Mailpit.

## Package layout (`com.vendora`, Spring Modulith)
One package per business module: `account store catalog cart coupon order payment refund shipping checkout review notification insight`, plus `mail` (sending + HTML skeleton) and `shared` (open: base classes, exceptions, utils, config).
```
order/            IOrderService, event records   <- the only things other modules may call
order/domain      entities, enums                (named interface "domain")
order/dto         DtoXxxRequest, DtoXxx          (named interface "dto")
order/internal    XxxServiceImpl, repository, mapper   never imported by another module
order/web         IRestXxxController + RestXxxControllerImpl
```
- `ModularityTest` (unit test, seconds) fails on access to another module's `internal`/`web`/`security`, on a dependency missing from the module's `package-info.java`, and on cycles. No exceptions (the order <-> payment cycle was removed in 5.3).
- Direction: account -> store -> catalog -> coupon -> cart -> order -> payment -> refund, shipping, checkout, review -> notification, insight (right side may use the left side). `insight` may use everyone; nobody uses `insight` or `notification` (business modules publish events, `notification` listens and reads); `account` knows no other business module.
- Need data from another module: add a narrow method to its `IXxxService`. Need it against the direction: define an interface in the lower module and implement it above (`account.StoreIdLookup`, `catalog.ProductRatingLookup`, `shared.audit.AuditTrail`), or publish an event.
- Domain events (`shared.DomainEvent`: `order.OrderPaid/OrderCancelled/SubOrderStatusChanged`, `refund.RefundDecided`) carry ids only and must be published inside a transaction (outside one the listeners never run). They are stored in `event_publication` (V6, Spring Modulith outbox) with the order and handled after commit.
- Events `account.UserRegistered` (creates the cart) and `store.CorporateUpgradeApproved` (deletes the cart) use plain `@EventListener`: same transaction, a failing listener rolls everything back.
- User deletion: `insight.UserDeletionServiceImpl` calls each module's `deleteForUser` in foreign-key order; a new table with a user FK must be added there.

## Adding an endpoint
1. Write the test first (service unit test, or integration test under `src/test/.../integration`).
2. `DtoXxxRequest` / `DtoXxx`, method on the module's `IXxxService`, implement in `internal/XxxServiceImpl`.
3. Method on `IRestXxxController` with `@PreAuthorize`, implement in `RestXxxControllerImpl`.
4. Security rule in `account/security/SecurityConfig` if needed; ownership in SpEL: `@storeSecurity.isStoreOwner`, `@securityService.isProductOwner`. **Always check resource ownership** (user may only touch their own orders/payments/addresses).

## Key entities
User (`RoleType` INDIVIDUAL/CORPORATE/ADMIN, TOTP fields) · Store (owned by CORPORATE user) · Product (images, Category, Store) · Order (master ↔ subOrders via `parentOrder`, one sub-order per store) · OrderItem · Payment (`checkoutSessionId`, `paymentIntentId`) · Shipment (per sub-order) · RefundRequest (item-level) · Review (`Sentiment` AI-classified) · StoreReview · Coupon · ProductQuestion · Wishlist · Cart/CartItem (Redis-cached).

## Order status flow
```
PENDING → PAID → PARTIALLY_SHIPPED → SHIPPED
                                   → PARTIALLY_DELIVERED → DELIVERED
                                                         → PARTIALLY_REFUNDED → REFUNDED
                                   → CANCELLED
```
Sub-order transitions live only in `order/domain/SubOrderState` (State pattern, enum); anything else throws `ORDER_TRANSITION_NOT_ALLOWED`. `Order.status` has no setter: use `markPaid/markShipped/markShipmentsCancelled/markDelivered/markRefunded/cancel` on sub-orders (on a master only when it has no sub-orders); the master then follows via `MasterOrderStatus.from`. PARTIALLY_SHIPPED is master-only. Sub-order DELIVERED sets `deliveredAt`. Tests set a status with `OrderTestStates.withStatus`.

## Refunds
Request (PENDING) within 7 days of `deliveredAt` → seller approves → APPROVED (saved, "money on its way") → provider refund outside any transaction (`RefundExecution`, idempotency key `refund-<id>-<attempt>`) → REFUNDED, or FAILED when the provider clearly refuses (seller may approve again, `attempt`+1). No clear answer (`RefundOutcome.UNKNOWN`) stays APPROVED; a job asks again with the same key after 2 min and stops with an ERROR log after 23 h (Stripe forgets keys after 24 h). Amount = price × qty − item `discountAmount`, capped at approval to what is left of the payment, in-flight refunds included (`REFUND_EXCEEDS_PAYMENT`; pre-V5 items have discount 0); or REJECTED with `rejectionReason`. Sub-order status cascades to master.

## Auth
- Web: JWT access (15 min) + refresh (7 days) as HttpOnly cookies, domain `COOKIE_DOMAIN`. OAuth2 redirect `${APP_BACKEND_URL}/login/oauth2/code/{provider}`.
- Mobile: `/api/auth/mobile/{login,refresh,logout,verify-totp}`, tokens in the body. `JwtAuthFilter` reads `Authorization: Bearer` first, then the cookie.
- 2FA: login returns `requiresTwoFactor` + `twoFactorPendingToken`; setup under `/api/users/2fa`. 10 BCrypt-hashed recovery codes (`RecoveryCodeService`, `xxxx-xxxx`, one use) work as `code` in `verify-totp` and `2fa/disable`. Web OAuth with 2FA sets only the `pending_2fa` cookie (path `/api/auth`) and redirects to `/oauth2/callback?twoFactor=required`; web `verify-totp` falls back to that cookie. 2FA endpoints are rate limited 5 per 5 min per IP (`AuthRateLimitFilter`).
- Account mails (verification, reset, welcome): `AccountMailer`, always sent directly, never through the outbox or queue. `EmailSender` = `ResendEmailSender` by default (`!dev`), `SmtpEmailSender` under profile `dev` (Mailpit, UI :8025). Register on an inactive LOCAL email only re-sends verification (never overwrites); reset-password activates it; `POST /api/auth/resend-verification` always answers 200.

## Payments (Stripe, iyzico)
- Web: `POST /api/payments/create` → Checkout Session URL. Mobile: `POST /api/payments/payment-intent?orderId=` → `clientSecret`.
- `com.stripe` is allowed only in `payment/internal/stripe` (`StripeIsolationTest`). Everyone else uses `PaymentGateways.get(provider)` inside payment, `PaymentRefunds` from other modules. A new provider = a `PaymentGateway` adapter + `PaymentProvider` value + migration for `payments_provider_check`.
- iyzico (`payment/internal/iyzico`, own signed HTTP client, not their SDK) exists only when `IYZICO_API_KEY` is set. `POST /api/payments/create` with `provider: IYZICO` → `redirectUrl`; the buyer comes back by a cross-site form POST to `/api/payments/iyzico/callback` (own CORS rule). Callback and webhook are only hints: the result is always asked by token.
- iyzico pages cannot be closed: each one is kept in `payment_pages` and asked until it can no longer be paid, also after the order was cancelled. iyzico repeats a repeated refund, so `IyzicoGateway.refund` looks for our key in their report first; never send an iyzico refund any other way.
- A total of 0 (coupon) is completed without a provider; so is the refund of a free item.
- `ResilientGateway` (circuit breaker per provider) wraps every adapter; only `fetch` is retried. Outage → `PAYMENT_PROVIDER_UNAVAILABLE` (503), refusal → `PAYMENT_FAILED` (400).
- Webhook `/api/payments/webhook`: `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `checkout.session.expired`, `payment_intent.succeeded`. Events whose metadata `site` is not our `APP_FRONTEND_URL` are ignored: local and staging share one Stripe account and their order ids overlap.
- Money no order waits for (order cancelled, or already paid by another charge) → `UnexpectedPaymentReceived` → refunded automatically through the outbox + ERROR log. A wrong amount or currency is never marked PAID.

## Product images
- `IFileStorageService` (Strategy; shared rules in `AbstractFileStorage`): disk by default, S3 with `app.storage.type=s3`. The stored address is always `/uploads/...` and equals the S3 key; with S3 `UploadRedirectController` answers it with a 302 to the CDN, so clients and old rows never change.
- Old rows: a bare file name means `/uploads/<name>`, `categories/...` is packed in the web app; `delete` ignores both.
- `delete` removes the file only after commit (a product with orders cannot be deleted and must keep its images).

## Notifications
- Order mails: `notification/internal/OrderMailListener` (one listener per mail) reads the order in a short transaction (`OrderReader`), renders a `MailTemplate` subclass, then hands it to `MailTransport`: `direct` (default, `EmailSender`) or `sns` (AWS only: SNS -> SQS -> `functions/notification-mail` Lambda). Buyer mails always show the master order number; shipped/delivered mails list only that package.
- Mail look: `mail/MailLayout` (tables + inline styles, no SVG) builds the page, button and footer; product cards live in `MailTemplate`. Image addresses must be absolute: always `layout.imageUrl(...)`. Delivery address in a mail = name + district/city only. Escape every user value (`MailLayout.escape`). Texts are pinned in `src/test/resources/mail-golden/`: change them on purpose and look at the result in a browser.
- Listeners are `@Async @TransactionalEventListener(id = ...)`, not `@ApplicationModuleListener` (it would hold a DB connection while sending). The `id` is stored in `event_publication`: never rename one; the same goes for event classes.
- `EventRetryJob`: every minute retries events 2 min–24 h old, then one ERROR log; completed rows go after 7 days. The mail key `<eventId>:<type>:<recipient id>` is Resend's `Idempotency-Key` (remembered 24 h), so retries send one mail. SMTP (`dev`) has no such protection.
- Never log mail addresses or content; provider error bodies can repeat the address.
- The bell: `NotificationListener` (who gets what) -> `NotificationSender` (stores once per `event_key`, then shows it live). No text is stored, clients render the type in their own language. A new type = `NotificationType` value + migration for `notifications_type_check` + a row in the web and mobile type tables.
- Live (SSE, `GET /api/notifications/stream`): `LiveUpdates` publishes to the Redis channel `live-updates`, every instance passes it to its own connections (`SseEmitterService`, max 10 per user, 30 min, ping every 25 s). Never repeated: clients read the API again after reconnecting. Without Redis only the same instance's users are reached.
- Push (Android, `FcmClient`, HTTP v1 without their SDK): exists only with `FIREBASE_CREDENTIALS`. `NotificationSender` publishes one `PushNeeded` per phone in the transaction that stores the entry, so a retry rings only the phone that missed it. Texts are in `PushText`: no amounts, no product names; price drops are never pushed (marketing consent). Phones (`push_devices`) are Firebase installation ids; one phone belongs to one user, `UNREGISTERED` deletes it.
- Open SSE connections must be closed on shutdown (`SseEmitterService.closeAll`), else every restart waits 30 s. Their end is an ASYNC dispatch without a user, permitted in `SecurityConfig`.
- `ProductPriceDropped` is published for a drop of 5 % or more of a product in stock; a buyer hears about the same favourite at most once in 7 days.
- Events published from an `@Async` listener need their own transaction, or the outbox silently ignores them (`UnexpectedPaymentRefunder`).

## Environment variables
`DB_URL, DB_USERNAME, DB_PASS, JWT_SECRET, MAIL_*, STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET_KEY, IYZICO_API_KEY, IYZICO_SECRET_KEY (empty = iyzico is not offered), FIREBASE_CREDENTIALS (`file:<path>` or `base64:<content>` of the service account; empty = no push), GOOGLE_CLIENT_ID/SECRET, GITHUB_CLIENT_ID/SECRET, AI_AGENT_URL, APP_CORS_ALLOWED_ORIGINS, APP_FRONTEND_URL, APP_BACKEND_URL, COOKIE_DOMAIN, REDIS_HOST, REDIS_PORT, REDIS_PASSWORD`, optional `MAIL_INSTAGRAM_URL` and `MAIL_CONTACT_ADDRESS` (mail footer; empty = not shown), `MAIL_TRANSPORT` (`direct` | `sns`), `EVENTS_SNS_TOPIC_ARN` (with `sns`), `STORAGE_TYPE` (`local` | `s3`), with `s3` also `STORAGE_S3_BUCKET`, `STORAGE_PUBLIC_BASE_URL`, `AWS_REGION`

## Gotchas
- The HTTP status of a `BaseException` comes from its `MessageType` constant (default 400; refresh-token errors 401, `TOO_MANY_ATTEMPTS` 429). Moving the rest to 403/404/409 is Phase 5: mobile reads `errorKey`/message only on 400, so change the clients first. Never use 401 for anything but a dead session (clients refresh on 401).
- `AuthServiceImpl.refresh` must not roll back on `BaseException` (reuse detection revokes, then throws). Reuse within 30 s of rotation is treated as a double refresh, not theft.
- Error bodies carry `exception.errorKey` = the `MessageType` enum name (`VALIDATION_ERROR` for bean validation); clients map on it, not on the duplicated numeric codes. `handler.Exception` shadows `java.lang.Exception` in that package.
- No `JOIN FETCH` / `@EntityGraph` yet — watch for N+1 on order and product lists.
- Test properties under `src/test/resources` hold dummy values only; keep it that way.
- Redis is optional at runtime: cart cache is cache-aside and rate-limit filters fail open on `DataAccessException`. New Redis calls must do the same.
- One open payment attempt per order: `createPaymentIntent` continues an open intent; any other open attempt is closed at the provider before a new one starts; paid or processing → PAYMENT_ALREADY_COMPLETED. Tests: integration tests share the fake Stripe `BaseIntegrationTest.STRIPE` (WireMock, stub by unique ids); never `mockStatic` Stripe classes.
- Local webhook 500 "No signatures found": the secret must be the one `stripe listen` prints. An OS variable `STRIPE_WEBHOOK_SECRET` silently overrides `.env` (Spring maps it to `stripe.webhook.secret`); restart the IDE after changing OS variables.
- A local `.env` can hide a missing test setting: a property without a default must also be in both `src/test/resources/application-*.properties`, or only CI fails.
- Lost webhooks: `PaymentReconciler` asks the provider for PENDING payments (on "Pay" again + a 5-min sweep over 2 min–24 h old ones) and marks them paid via `PaymentCompletion.completePayment` in a REQUIRES_NEW transaction, so the PAYMENT_ALREADY_COMPLETED thrown right after does not roll it back. Sweep is pushed out in test properties (`app.payments.reconcile-initial-delay-ms`).
- Coupons go through `CouponReservation`: order placed → `CouponUsage` RESERVED (counts toward the limit, not `usageCount`), paid → USED + `usageCount`+1, cancelled/expired → row deleted. Limit checks = `usageCount` + RESERVED, on apply and again at order creation. At order creation `CouponReservation.lockForOrder` locks the coupon row (`PESSIMISTIC_WRITE`) and re-runs every check at current prices; a coupon with no items of its store in the cart is ignored, not used up.
- Order totals are computed at order time from current product prices, never from the cart's stored totals. The coupon discount is spread over the coupon store's lines (`OrderItem.discountAmount`, `DiscountAllocator`: leftover cents one at a time to the largest line with room, never above a line); sub-order `grandTotal` = subtotal − its discount.
- `UnpaidOrderExpiry` cancels master orders PENDING > 30 min (`app.orders.unpaid-timeout-minutes`), but first `PaymentReconciler.closeIfUnpaid` asks Stripe: charged → marked PAID, open intent/checkout → cancelled/expired so a cancelled order can't be paid. Sweep pushed out in test properties. The buyer's own `cancelByBuyer` does the same check first and answers ORDER_CANNOT_BE_CANCELLED when Stripe has the money (or can't be reached).
- Checkout = `checkout/CheckoutFacade` (placeOrder, completePayment, cancelByBuyer, expireIfUnpaid); `POST /api/orders/create` and `PUT /api/orders/{id}/cancel` live in `checkout/web`. Payment success reaches it through `payment.PaymentCompletion` (implemented in checkout, so payment never imports checkout). Locks: placeOrder cart -> coupon -> products; completePayment, cancel and expiry lock the master order row (`IOrderService.lockMasterOrder`) and re-check PENDING. Never ask Stripe while holding that lock: `PaymentReconciler.markPaid` opens REQUIRES_NEW and would wait on its own caller. A repeat payment success is a no-op.
- Schema changes = new `src/main/resources/db/migration/V<n>__*.sql`, never `ddl-auto=update`; Hibernate is `validate`, so entity and migration must match. Existing DBs are baselined at V1 (`baseline-on-migrate`).
- Column defaults: use `@ColumnDefault`, never a `columnDefinition` with `default ...` — `ddl-auto=update` re-issues the definition as an invalid `ALTER COLUMN ... SET DATA TYPE` on every start.
- Stock changes on sale/cancel/refund only through `IProductService.reduceStock/increaseStock` (one atomic `UPDATE` each), products in ascending id order (else deadlock). Product update with `stockQuantity: null` keeps the stock.
- `/error` must stay `permitAll`, otherwise every unhandled exception reaches clients as an empty 401.
- Public GETs (SecurityConfig): products, stores, `/api/reviews/product/**`, questions, store-reviews, `/api/shipments/track/*` (slim `DtoShipmentTracking`, no address/orderId). Refund approve/reject require the caller to own `storeId`.
- `User.firstName/lastName` (nullable, 50): public names come from `account/ReviewerName.of(user)` (`Furkan D.`, falls back to the e-mail mask `F*** D***` for users without names), never the raw email. Names are edited via `PUT /api/customer-profiles/my-profile/update`. `DtoProduct.averageRating/reviewCount` are filled by one grouped query (`ReviewRepository.findRatingStats`) — keep it batched for lists.
- `@Async` methods (mails) get plain values or ids only, never JPA entities: the mail thread would lazy-load through the caller's Hibernate session and crash the caller (was a webhook 500: "Illegal pop() with non-matching JdbcValuesSourceProcessingState").
- `String.format` with numbers always needs a `Locale`: dev machines are Turkish (`39,98`), CI and Docker are English (`39.98`).
- CI (`.github/workflows/ci.yml`) runs tests on every branch and PR and never deploys. `release.yml` (every merge to `main`, by hand or a `v*` tag) runs CI, then pushes the image to GHCR; there is no deploy job yet.

## Architecture direction (Phase 5)
Done: modules (5.2), State + checkout Facade (5.3), domain events (Observer) + transactional outbox + mail Strategy/Template Method (5.4), storage Strategy (5.4b). payment Adapter/Factory/Decorator + safe refunds (5.5a), iyzico (5.5b). Next: coupon Strategy (5.9). Messaging is AWS SNS + SQS + Lambda (not RabbitMQ), switched on in Phase 6. Patterns only where they remove real complexity.
