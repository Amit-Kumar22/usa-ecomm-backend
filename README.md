# Bihari Bazaar API

Backend for a cross-border D2C store selling authentic Bihari food products (Thekua, Sattu,
Makhana, Tilkut, pickles, …) to retail customers in the USA. Inventory sits in our origin warehouse
in Bihar, and every order ships internationally from there to the customer's US address.

Spring Boot 3.5 · Java 21 · MySQL 8 · Flyway · Spring Security (JWT) · springdoc-openapi.
It is a modular monolith organised by feature.

---

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker | 24+ | Local MySQL, plus Testcontainers for `mvn verify` |

## Run locally

```bash
cp .env.example .env          # adjust values if needed; .env is git-ignored
docker compose up -d --wait   # MySQL 8.4 on 127.0.0.1:3316, Mailpit on :1025 (UI http://localhost:8025)
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

In the `local` profile the app reads `.env` itself (`spring.config.import`). Real environment
variables override it.

| What | URL |
|---|---|
| Health | http://localhost:8090/actuator/health |
| Swagger UI | http://localhost:8090/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8090/v3/api-docs/{public\|customer\|admin\|warehouse} |

To run the API in a container as well (still local only), use `docker compose --profile app up -d --build`.

## Build & test

```bash
mvn clean verify      # unit tests (*Test, surefire) + integration tests (*IT, failsafe, Testcontainers MySQL)
mvn test              # unit tests only, no Docker needed
```

## Profiles

| Profile | Purpose |
|---|---|
| `local` | Developer machine. Readable console logs, Swagger open, Mailpit SMTP, reads `.env`. |
| `test` | Automated tests. The datasource comes from Testcontainers. |
| `prod` | VPS. Binds to `127.0.0.1:8090` behind Nginx, JSON logs to `${LOG_PATH}`, Swagger off by default. |

`spring.jpa.hibernate.ddl-auto=validate` is set in every profile. Only Flyway changes the schema.

## Environment variables

| Variable | Required | Profiles | Description |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | yes | all | `local` or `prod` |
| `DB_URL` | yes | local, prod | JDBC URL, e.g. `jdbc:mysql://127.0.0.1:3306/biharibazaar` |
| `DB_USERNAME` | yes | local, prod | Database user |
| `DB_PASSWORD` | yes | local, prod | Database password |
| `CORS_ALLOWED_ORIGINS` | prod | local, prod | Comma-separated exact origins (storefront, admin console) |
| `MAIL_HOST` | prod | local, prod | SMTP host (local default `localhost` → Mailpit) |
| `MAIL_PORT` | no | local, prod | SMTP port (local `1025`, prod default `587`) |
| `MAIL_USERNAME` | prod | local, prod | SMTP user |
| `MAIL_PASSWORD` | prod | local, prod | SMTP password |
| `JWT_SECRET` | yes | local, prod | HS256 signing key for access tokens, ≥ 32 chars (`openssl rand -base64 48`) |
| `TOKEN_HASH_SECRET` | yes | local, prod | HMAC key for stored refresh tokens, OTPs and reset links, ≥ 32 chars, different from `JWT_SECRET` |
| `JWT_ISSUER` | no | all | `iss` claim. Default `biharibazaar-api` |
| `GOOGLE_CLIENT_IDS` | no | all | Comma-separated Google OAuth client ids (web, Android). Empty disables Google sign-in |
| `ADMIN_EMAIL` | first start | all | Bootstrap SUPER_ADMIN email, created once if it does not exist |
| `ADMIN_PASSWORD` | first start | all | Bootstrap SUPER_ADMIN password. Must meet the password policy, or startup fails |
| `ADMIN_FULL_NAME` | no | all | Default `Super Admin` |
| `STOREFRONT_URL` | prod | local, prod | Base URL for customer email links (`/reset-password?token=`) |
| `ADMIN_CONSOLE_URL` | prod | local, prod | Base URL for staff invitation links (`/accept-invite?token=`) |
| `MAIL_FROM` | prod | local, prod | Sender address |
| `MAIL_FROM_NAME` | no | all | Sender name. Default `Bihari Bazaar` |
| `SUPPORT_EMAIL` | prod | local, prod | Reply-To address and the contact shown in emails |
| `DATA_ENCRYPTION_KEY` | yes | local, prod | Base64 of 32 random bytes (`openssl rand -base64 32`); AES-256-GCM key for supplier bank details. Never change it once data exists. |
| `ORIGIN_WAREHOUSE_CODE` | first start | all | Code of the origin warehouse created on first start (e.g. `IN-BR-PAT-01`) |
| `ORIGIN_WAREHOUSE_NAME`, `_ADDRESS_LINE1`, `_ADDRESS_LINE2`, `_CITY`, `_STATE`, `_POSTAL_CODE`, `_COUNTRY`, `_TIME_ZONE`, `_CONTACT_NAME`, `_CONTACT_PHONE`, `_CONTACT_EMAIL` | no | all | Its details (country defaults to `IN`, time zone to `Asia/Kolkata`) |
| `INVENTORY_MIN_SHELF_LIFE_DAYS` | no | all | Minimum shelf life left at expected delivery. Default `30` |
| `INVENTORY_DELIVERY_TRANSIT_DAYS` | no | all | Expected days from Bihar to US delivery. Default `10` |
| `INVENTORY_ADJUSTMENT_APPROVAL_THRESHOLD_INR` | no | all | Adjustments worth more than this need ADMIN approval. Default `5000` |
| `INVENTORY_ALERT_EMAILS` | no | all | Recipients of the 09:00 IST alert; empty = all active ADMIN/SUPER_ADMIN users |
| `PACKAGING_FEE_USD` | no | all | Packaging fee per order. Default `0.00` |
| `FREE_SHIPPING_THRESHOLD_USD` | no | all | Goods value after discounts from which STANDARD shipping is free. Default blank (never free) |
| `SHIPPING_BOX_WEIGHT_G` | no | all | Box and packing weight added to every order. Default `250` |
| `SHIPPING_STANDARD_MIN_DAYS`, `_MAX_DAYS` | no | all | STANDARD delivery estimate in business days. Default `7` and `12` |
| `SHIPPING_EXPRESS_MIN_DAYS`, `_MAX_DAYS` | no | all | EXPRESS delivery estimate in business days. Default `3` and `5` |
| `ORDER_MIN_VALUE_USD` | no | all | Least goods value at selling prices, before a coupon. Default `0.00` (no minimum) |
| `ORDER_MAX_WEIGHT_G` | no | all | Heaviest package accepted, including the box. Default `20000` |
| `STORAGE_PROVIDER` | no | all | `LOCAL` (disk, local default) or `S3` (prod default: AWS S3, Cloudflare R2, DigitalOcean Spaces) |
| `STORAGE_PUBLIC_BASE_URL` | prod | all | CDN/bucket base URL images are served from. Local default `http://localhost:8090/media` |
| `STORAGE_BUCKET` | S3 | all | Bucket name |
| `STORAGE_REGION` | S3 | all | AWS region, or `auto` for R2. Default `auto` |
| `STORAGE_ENDPOINT` | R2/Spaces | all | Custom endpoint; blank for AWS S3 |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | S3 | all | Credentials with put/get/delete on the bucket |
| `STORAGE_PATH_STYLE_ACCESS` | no | all | `true` for providers that need path-style URLs. Default `false` |
| `MEDIA_LOCAL_DIR` | no | local | Disk directory for local storage. Default `./var/media` |
| `SWAGGER_ENABLED` | no | prod | `true` serves API docs in prod, restricted to ADMIN/SUPER_ADMIN. Default `false` |
| `LOG_PATH` | no | prod | Log directory. Default `/var/log/biharibazaar-api` |
| `MYSQL_DATABASE`, `MYSQL_ROOT_PASSWORD`, `MYSQL_HOST_PORT` | compose | — | Used only by `docker-compose.yml` |

The payments phase adds `PAYPAL_MODE` (`sandbox` or `live`), `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET`, `PAYPAL_WEBHOOK_ID`, `PAYPAL_RETURN_URL` and `PAYPAL_CANCEL_URL`. See `.env.example`.

## Authentication

| Item | Behaviour |
|---|---|
| Access token | HS256 JWT, 15 minutes. Claims: `sub` = user publicId, `roles`, `token_use=access`. Send as `Authorization: Bearer`. |
| Refresh token | Opaque, 30 days, single use. Rotated on every `/auth/refresh`. Stored only as an HMAC. Replaying a rotated token revokes the whole sign-in family (`REFRESH_TOKEN_REUSED`). |
| Email OTP | 6 digits, 10 minutes, 5 attempts. 60 s cool-down between sends and at most 5 sends per hour (429 + `Retry-After`). |
| Lockout | 5 wrong passwords → `423 ACCOUNT_LOCKED` for 15 minutes (`Retry-After`). |
| Password policy | 10–64 characters with upper case, lower case, a digit and a symbol. BCrypt strength 12. |
| Rate limits | Per client IP (Bucket4j, in-memory), configured under `app.rate-limit.rules`. Login is limited to 10/min, register to 5/10 min, OTP to 10/10 min, password reset to 5/15 min, refresh to 30/min and public endpoints to 120/min. |
| Session revocation | Blocking a user, changing their roles, a password change/reset or account deletion revokes refresh tokens immediately. Access tokens already issued expire within 15 minutes. |
| Google sign-in | `POST /auth/google` with an ID token. The token is verified server-side (signature, `iss`, `aud` ∈ `GOOGLE_CLIENT_IDS`, `exp`). It links to an existing account with the same email. |

Emails (OTP, welcome, password reset, password changed, staff invitation) are Thymeleaf templates in
`src/main/resources/templates/email/`. They are sent after the transaction commits, on a bounded async
executor. Locally they land in Mailpit at http://localhost:8025.

## Catalog

| Item | Behaviour |
|---|---|
| Products | DRAFT → ACTIVE → ARCHIVED. ACTIVE requires an active category, ≥ 1 active variant, ≥ 1 image, short description, ingredients, a complete FDA Nutrition Facts panel, shelf life and an HS code (`422 PRODUCT_NOT_PUBLISHABLE` lists what is missing). |
| Money | Selling price and compare-at price are in USD; cost price is in INR and appears only in admin responses. |
| Slugs | Generated from the name with ICU transliteration (`ठेकुआ` → `thekua`), unique with `-2`, `-3` suffixes. They stay stable on rename unless changed explicitly. |
| Search | `ProductSearchService` interface. The MySQL implementation uses a FULLTEXT index (boolean mode, prefix terms) on name, descriptions and tags. Filters: category (including sub-categories), price range, tags, veg, in stock and collection. Sorts: relevance, popular, newest, price_asc, price_desc and featured. |
| Stock status | `StockAvailabilityService` returns `IN_STOCK`, `LOW_STOCK` or `OUT_OF_STOCK` computed from sellable batches (see Inventory). |
| Media | `MediaStorageService` with local-disk and S3-compatible implementations. Images can be uploaded via multipart, or via a pre-signed PUT followed by `/complete`. Only JPEG, PNG and WebP are accepted, checked by file signature, up to 5 MB. URLs are built from `STORAGE_PUBLIC_BASE_URL` at read time. |
| Caching | Caffeine. The category tree is cached for 1 h, product detail and related products for 30 min, and the home feed for 2 min. All are cleared after any admin catalog change commits. Product detail stock status is computed per request. |
| CSV | `GET /admin/catalog/products/export` and `POST /admin/catalog/products/import?dryRun=`. One row per variant. The import is all-or-nothing and returns a per-row error report. Products are matched by slug and variants by SKU. Spreadsheet formulas are neutralised on export. |

## Inventory & procurement

| Item | Behaviour |
|---|---|
| Flow | Supplier → purchase order (INR, DRAFT → SENT) → goods receipt (GRN) creates one QC-pending batch per line → QC PASSED makes it sellable; FAILED writes it off as damaged. |
| Sellable stock | `sum(qty_available - qty_reserved)` over batches that are QC-passed, not expired, in an active warehouse, and expire on or after *today (IST) + transit days + minimum shelf life*. |
| FEFO | Reservations take the batch that expires first. |
| Reservations | `InventoryReservationService.reserve/confirm/release/consume` for the order module. All-or-nothing, 15-minute TTL until confirmed, released by a job every minute. |
| Concurrency | Batch rows are locked `SELECT … FOR UPDATE` in a fixed order at READ COMMITTED, with retry on lock contention. `CHECK (qty_reserved <= qty_available)` is enforced in the database. A 40-thread test proves no oversell. |
| Ledger | `stock_movements` records every change, with deltas and the resulting balances. It is insert-only in code (immutable entity, a repository without update or delete). It is not enforced by DB triggers, because creating triggers needs SUPER when binary logging is on. |
| Adjustments | Applied at once up to the INR value threshold; above it they wait for an ADMIN other than the requester. |
| Jobs (ShedLock, JDBC) | Release expired reservations (every minute). Mark expired batches (00:10 IST). Low-stock and near-expiry email to admins (09:00 IST). Each job runs once even with several instances. |
| Supplier bank details | AES-256-GCM encrypted JSON (`v1:` prefix, random IV), masked in responses. Shown in full only to SUPER_ADMIN, and each access is logged. |

## Cart, pricing & checkout

Before the first order an admin must set the **shipping zones and rates**, the **duty rates** and the
**customs fee**. No rates are seeded. A missing rate stops checkout (`SHIPPING_UNAVAILABLE`,
`DUTIES_NOT_CONFIGURED`) and never counts as zero, because with DDP the business pays any difference.

| Item | Behaviour |
|---|---|
| Guest cart | The first `POST /cart/items` returns a `cartToken` (UUID generated by the server; only its HMAC is stored). Send it as `X-Cart-Token`. Idle guest carts are deleted after 30 days. |
| Merge on login | Send `X-Cart-Token` to login, Google sign-in or verify-email. Quantities are added up to each product's limit, and the guest cart is deleted. A failed merge never fails the login; retry with `POST /cart/merge`. |
| Cart reads | Price, stock, limits and visibility are checked on every read. Lines carry `PRICE_CHANGED`, `UNAVAILABLE`, `OUT_OF_STOCK`, `INSUFFICIENT_STOCK` or `MAX_QUANTITY_EXCEEDED`. `PRICE_CHANGED` stays until the shopper accepts it and does not block checkout. |
| Total | `itemsSubtotal - itemDiscount - couponDiscount + shippingFee + packagingFee + importDuties + customsFees + salesTax`, also enforced by a database CHECK. `itemsSubtotal` uses compare-at prices. |
| Rounding | Half up to the cent: duties per line, tax once per order. A coupon is split across lines with the largest remainder method, so the lines always add up exactly. |
| Coupons | Discount goods only. Category restrictions include sub-categories; a category or product match is enough. Unpaid orders count towards the limits until they expire. Deleted codes stay reserved. |
| Weight | Package = items + box. Volumetric = total item volume / 5000. The larger one is charged. An item without dimensions counts with its shipping weight. |
| Shipping | `ShippingRateProvider`. The current implementation uses admin-managed zones (a state is in at most one) and weight slabs (`upToWeightG` is inclusive). |
| Duties | `DutyCalculator`. Longest matching HS code (10, 8, 6, then 4 digits) on the discounted line value, plus the customs fee. There is no duty-free minimum. Rates must include any additional tariffs. |
| Sales tax | `SalesTaxCalculator`. Only states with an enabled rule are taxed. Each rule says whether shipping (with packaging) and duties (with customs fees) are taxable. |
| Placing an order | One transaction saves the idempotency key, stock hold, order, coupon use and emptied cart. Deadlocks retry the whole transaction. `expectedTotal` must match the new total (`409 CHECKOUT_TOTAL_CHANGED`). At most 3 unpaid orders per user. |
| `Idempotency-Key` | Required on `POST /orders` and kept for 24 hours. The same key and body return the same order in its current state, with `Idempotent-Replayed: true`. A different body gives `422 IDEMPOTENCY_KEY_REUSED`. A failed attempt does not use up the key. |
| Unpaid orders | Payable until `payment.expiresAt` (the stock hold, 15 minutes). A job then marks them `EXPIRED`, releases the stock and coupon, and returns the items to the cart. |

## Folder structure

```
src/main/java/com/biharibazaar/api
├── auth/              register, OTP, login, JWT + refresh rotation, password reset, Google, bootstrap admin
├── user/              users, profile, account deletion, US address book, US states
├── admin/             staff user management
├── catalog/           categories, products, variants, images, collections, banners, search, CSV
├── media/             uploads, local/S3 storage, CDN URLs
├── inventory/         warehouses, batches, FEFO reservations, ledger, adjustments, jobs
├── procurement/       suppliers, purchase orders, goods receipts
├── notification/      NotificationService, SMTP sender, email templates
├── common/            shared building blocks
│   ├── domain/        BaseEntity (id, publicId, audit columns, @Version)
│   ├── money/         Money value object (minor units + ISO-4217 currency)
│   ├── error/         ErrorCode, ApiException family, ProblemDetailFactory, GlobalExceptionHandler
│   ├── web/           PageResponse, ApiResponse, ApiPaths, HttpHeaderNames
│   ├── tracing/       RequestTraceFilter (X-Request-Id → MDC traceId)
│   └── idempotency/   Idempotency-Key storage
├── config/            AppProperties, Clock, JPA auditing, cache, OpenAPI
├── security/          SecurityConfig, CORS, roles, auditor, 401/403 problem writer
├── cart/              user and guest carts, merge, wishlist
├── pricing/           price breakdown, coupons, import duties, sales tax
├── shipping/          parcel weights, zones, rate table, ShippingRateProvider
├── order/             checkout preview, order creation, expiry of unpaid orders
├── payment/ review/ audit/
src/main/resources
├── application.yml, application-{local,test,prod}.yml
├── logback-spring.xml
└── db/migration/      Flyway V{n}__description.sql
```

Each feature module is laid out as `controller → service (interface + impl) → repository`, with
`dto/` (Java records), `mapper/` (MapStruct) and `domain/` (entities) packages.

## Coding conventions

**API**
- Base path is `/api/v1`. Audience prefixes: `/public/**` (anonymous), `/**` (customer), `/admin/**`,
  `/warehouse/**`. Build mappings from `ApiPaths`.
- Never return an entity from a controller. Request and response bodies are records in `dto/`.
- Expose `publicId` (UUID string) and never the numeric `id`.
- Responses: a single resource is returned as the DTO itself. Lists use `PageResponse<T>` with `page`
  (zero-based), `size` (max 100) and `sort`. Commands with no resource return `ApiResponse` or 204.
- Errors are RFC 7807 `application/problem+json` with `type`, `title`, `status`, `detail`, `instance`,
  `errorCode`, `timestamp`, `traceId` and `fieldErrors[]`. To fail a request, throw `NotFoundException`,
  `ConflictException`, `BusinessRuleException` or `ForbiddenException`. Don't build error responses by hand.
  Add new codes to `ErrorCode`, and never rename existing ones.
- Every endpoint needs `@Valid` input, `@PreAuthorize`, the correct status codes, and OpenAPI
  `@Operation`/`@ApiResponse` annotations.
- `POST /orders` and the payment endpoints accept an `Idempotency-Key` header, stored in `idempotency_keys`.

**Persistence**
- Entities extend `BaseEntity`. Use Lombok `@Getter` (plus `@Setter`, `@Builder` only where needed).
  Never put `@Data`, `@EqualsAndHashCode` or `@ToString` on entities. Write explicit protected
  no-arg constructors.
- Money is `Money` (`BIGINT amount_minor` + `CHAR(3) currency`), never `double`, `float` or `BigDecimal` columns.
- Time is `Instant` mapped to `DATETIME(6)`, always UTC. Inject `Clock` and don't call `Instant.now()`.
  Convert to Asia/Kolkata (warehouse) or US time zones only in the presentation layer.
- Weights are `INT` grams. Dimensions are `INT` millimetres.
- Enums are stored as `VARCHAR` with `@Enumerated(STRING) @JdbcTypeCode(SqlTypes.VARCHAR)`, plus a
  `CHECK` constraint in SQL. Map `CHAR(n)` columns with `@JdbcTypeCode(SqlTypes.CHAR)`.
- Catalog and user data is soft-deleted (`deleted_at`). Orders, payments and stock movements are never deleted.
- Every schema change gets a new Flyway file: `V{n}__snake_case_description.sql`, using InnoDB and
  `utf8mb4_0900_ai_ci`. Never edit a migration that has already been applied.

**Operations**
- Every request gets a `traceId`, taken from a valid incoming `X-Request-Id` or generated. It is
  echoed back in the response header and included in logs and problem responses.
- Never log passwords, tokens, card data or full request bodies. Prod JSON logs mask the common
  secret fields as a safety net.
- Actuator exposes only `health` (public, with component status and no details) and `info`
  (admin roles only).
- Configuration lives under `app.*` (`AppProperties`, validated at startup). Secrets come only from
  environment variables.

## Deployment (outline)

The VPS runs the jar under systemd with `SPRING_PROFILES_ACTIVE=prod`, listening on
`127.0.0.1:8090`. The existing Nginx reverse-proxies `https://api.<domain>` to it with Let's Encrypt
TLS and sets `X-Forwarded-*`. MySQL 8 runs on the same host on port 3306. Don't use or change
ports 3001, 3007–3010, 4200, 5050, 7979, 8082, 8085, 8088, 27017 or 33060. They belong to other
applications.
