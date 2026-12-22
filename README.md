# Bihari Bazaar API

Backend for a cross-border D2C store selling authentic Bihari food products (Thekua, Sattu,
Makhana, Tilkut, pickles, …) and Indian clothing (lehenga, chunari, kurta, saree, …) to retail customers
in the USA. Inventory sits in our origin warehouse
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
| `JWT_ACCESS_TOKEN_TTL` | no | all | Access token lifetime, e.g. `15m`, `12h`, `2d`. Default `2d` |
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
| `PAYPAL_MODE` | no | all | `sandbox` (default) or `live` |
| `PAYMENT_ALLOW_LIVE` | live | all | Safety switch. With `PAYPAL_MODE=live` the app does not start unless this is `true`. Default `false` |
| `PAYPAL_CLIENT_ID`, `PAYPAL_CLIENT_SECRET` | payments | all | REST app credentials for the chosen mode. Without them the app starts, and payment endpoints answer `503 PAYMENTS_NOT_CONFIGURED` |
| `PAYPAL_WEBHOOK_ID` | webhooks | all | Id of the webhook in the same REST app. Without it webhooks are refused |
| `PAYPAL_RETURN_URL`, `PAYPAL_CANCEL_URL` | web | all | Website pages PayPal returns to. Must be `https` in live mode |
| `PAYPAL_ANDROID_RETURN_URL`, `PAYPAL_ANDROID_CANCEL_URL` | Android | all | Deep links of the Android app |
| `PAYMENT_ALERT_EMAILS` | no | all | Who is told about orders that need review; empty = all active ADMIN/SUPER_ADMIN users |
| `FULFILMENT_REQUIRE_PRIOR_NOTICE` | no | all | Food parcels need an FDA Prior Notice number before shipping. Default `true` |
| `ISSUE_REPORT_WINDOW` | no | all | How long after delivery customers can report problems. Default `7d` |
| `REPORT_TIME_ZONE` | no | all | Dashboard and report days start at midnight here. Default `America/New_York` |
| `MAIL_PROVIDER` | no | all | `SMTP` (default, uses `MAIL_HOST`…) or `SES` (Amazon SES API) |
| `SES_REGION` | SES | all | SES region. Default `us-east-1` |
| `SES_ACCESS_KEY` / `SES_SECRET_KEY` | no | all | IAM key with `ses:SendEmail`. Blank: the default AWS credentials (instance role) |
| `API_PUBLIC_URL` | no | all | Public URL of this API. When set, marketing emails get one-click unsubscribe in Gmail/Yahoo. Default blank |
| `BRAND_LOGO_URL` | no | all | https URL of the logo in emails. Blank shows the brand name |
| `BRAND_PRIMARY_COLOR`, `BRAND_BACKGROUND_COLOR` | no | all | Email colours, `#rrggbb`. Default `#8a3b12` and `#f6f1e9` |
| `FCM_CREDENTIALS_FILE` | push | all | Path of the Firebase service account JSON on the server (chmod 600). Blank: no push notifications |
| `FCM_PROJECT_ID` | no | all | Firebase project. Blank: the one in the service account file |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM` | SMS | all | All three set enables order texts. `TWILIO_FROM` is an E.164 number or a Messaging Service SID (`MG…`) |
| `CART_REMINDER_ENABLED` | no | all | Abandoned cart emails (only with marketing consent). Default `true` |
| `CART_REMINDER_AFTER` | no | all | How long a cart must be untouched first. Default `6h` |
| `PAYMENT_RECONCILE_MIN_AGE` | no | all | Reconciliation leaves newer payments alone. Default `5m` |
| `STORAGE_PROVIDER` | no | all | `LOCAL` (disk, local default) or `S3` (prod default: AWS S3, Cloudflare R2, DigitalOcean Spaces) |
| `STORAGE_PUBLIC_BASE_URL` | prod | all | CDN/bucket base URL images are served from. Local default `http://localhost:8090/media` |
| `STORAGE_BUCKET` | S3 | all | Bucket name |
| `STORAGE_REGION` | S3 | all | AWS region, or `auto` for R2. Default `auto` |
| `STORAGE_ENDPOINT` | R2/Spaces | all | Custom endpoint; blank for AWS S3 |
| `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY` | S3 | all | Credentials with put/get/delete on the bucket |
| `STORAGE_PATH_STYLE_ACCESS` | no | all | `true` for providers that need path-style URLs. Default `false` |
| `MEDIA_LOCAL_DIR` | no | local | Disk directory for local storage. Default `./var/media` |
| `SWAGGER_ENABLED` | no | prod | `true` serves API docs in prod, restricted to ADMIN/SUPER_ADMIN. Default `false` |
| `AI_PROVIDER` | no | all | Default AI for product drafts: `GEMINI` or `CLAUDE`. Default `NONE` (off) |
| `GEMINI_API_KEY` | no | all | Google AI Studio key. Makes Gemini available for AI drafts |
| `GEMINI_MODEL` | no | all | Gemini model that accepts images and JSON-schema output. Default `gemini-3.6-flash` |
| `GEMINI_FALLBACK_MODEL` | no | all | Free backup model tried once when the main Gemini model is busy, fails or times out. Default `gemini-3.5-flash-lite`; blank turns it off |
| `GEMINI_READ_TIMEOUT` | no | all | How long to wait for one Gemini answer before trying the backup. Default `45s` |
| `GEMINI_THINKING_LEVEL` | no | all | `low`, `medium` or `high`; lower answers faster. Default `low`; blank sends none |
| `CLAUDE_API_KEY` | no | all | Claude Console API key (paid, prepaid credits). Makes Claude available for AI drafts |
| `CLAUDE_MODEL` | no | all | Claude model. Default `claude-opus-5-6` (needs 30-day data retention on the Console org) |
| `CLAUDE_EFFORT` | no | all | `low`, `medium`, `high`, `xhigh` or `max`; lower answers faster and costs less. Default `low` |
| `AI_DRAFT_DAILY_LIMIT` | no | all | AI drafts allowed per day for the whole store (IST, in memory). Default `100` |
| `LOG_PATH` | no | prod | Log directory. Default `/var/log/biharibazaar-api` |
| `MYSQL_DATABASE`, `MYSQL_ROOT_PASSWORD`, `MYSQL_HOST_PORT` | compose | — | Used only by `docker-compose.yml` |


## Authentication

| Item | Behaviour |
|---|---|
| Access token | HS256 JWT, 2 days by default (`JWT_ACCESS_TOKEN_TTL`). Claims: `sub` = user publicId, `roles`, `token_use=access`. Send as `Authorization: Bearer`. |
| Refresh token | Opaque, 30 days, single use. Rotated on every `/auth/refresh`. Stored only as an HMAC. Replaying a rotated token revokes the whole sign-in family (`REFRESH_TOKEN_REUSED`). |
| Email OTP | 6 digits, 10 minutes, 5 attempts. 60 s cool-down between sends and at most 5 sends per hour (429 + `Retry-After`). |
| Lockout | 5 wrong passwords → `423 ACCOUNT_LOCKED` for 15 minutes (`Retry-After`). |
| Password policy | 10–64 characters with upper case, lower case, a digit and a symbol. BCrypt strength 12. |
| Rate limits | Per client IP (Bucket4j, in-memory), configured under `app.rate-limit.rules`. Login is limited to 10/min, register to 5/10 min, OTP to 10/10 min, password reset to 5/15 min, refresh to 30/min and public endpoints to 120/min. |
| Session revocation | Blocking a user, changing their roles, a password change/reset or account deletion revokes refresh tokens immediately. Access tokens already issued keep working until they expire (2 days by default, `JWT_ACCESS_TOKEN_TTL`). |
| Google sign-in | `POST /auth/google` with an ID token. The token is verified server-side (signature, `iss`, `aud` ∈ `GOOGLE_CLIENT_IDS`, `exp`). It links to an existing account with the same email. |

Emails (OTP, welcome, password reset, password changed, staff invitation) are Thymeleaf templates in
`src/main/resources/templates/email/`. They are sent after the transaction commits, on a bounded async
executor. Locally they land in Mailpit at http://localhost:8025.

## Catalog

| Item | Behaviour |
|---|---|
| Products | DRAFT → ACTIVE → ARCHIVED. ACTIVE requires an active category, ≥ 1 active variant, ≥ 1 image, short description and an HS code. Food also needs ingredients, a complete FDA Nutrition Facts panel and shelf life (`422 PRODUCT_NOT_PUBLISHABLE` lists what is missing). |
| Clothing | `productType: APPAREL` (FOOD when omitted). The `apparel` object holds gender, fabric, fibre content, work, set contents, stitch type, care instructions and a size chart (columns × sizes, IN or CM). Publishing needs fibre content, care instructions, a non-food HS code and a size on every active variant. Food fields (veg, ingredients, nutrition, allergens, shelf life) are cleared for clothing. On update, leaving out `productType` or `apparel` keeps the current value. |
| Sizes & colours | Clothing variants have a `size` (required; `2xl` is stored as `XXL`, `free size` as `Free Size`) and optional `colour` and `colourHex` swatch. A size + colour pair is unique within a product. The variant name defaults to `M / Maroon`. Food variants may not have a size or colour. |
| Money | Selling price and compare-at price are in USD; cost price is in INR and appears only in admin responses. |
| Slugs | Generated from the name with ICU transliteration (`ठेकुआ` → `thekua`), unique with `-2`, `-3` suffixes. They stay stable on rename unless changed explicitly. |
| Search | `ProductSearchService` interface. The MySQL implementation uses a FULLTEXT index (boolean mode, prefix terms) on name, descriptions and tags. Filters: category (including sub-categories), price range, tags, veg, in stock, collection, `type` (food or apparel), `sizes`, `colours`, `fabrics` and `gender`. Lists show each product's sizes (smallest first) and colour swatches. `GET /public/catalog/filters` returns the sizes, colours and fabrics of matching products with counts. Sorts: relevance, popular, newest, price_asc, price_desc and featured. |
| Stock status | `StockAvailabilityService` returns `IN_STOCK`, `LOW_STOCK` or `OUT_OF_STOCK` computed from sellable batches (see Inventory). |
| Media | `MediaStorageService` with local-disk and S3-compatible implementations. Images can be uploaded via multipart, or via a pre-signed PUT followed by `/complete`. Only JPEG, PNG and WebP are accepted, checked by file signature, up to 5 MB. URLs are built from `STORAGE_PUBLIC_BASE_URL` at read time. |
| Caching | Caffeine. The category tree is cached for 1 h, product detail and related products for 30 min, and the home feed for 2 min. All are cleared after any admin catalog change commits. Product detail stock status is computed per request. |
| AI drafts | `POST /admin/catalog/products/ai-draft` with up to 5 uploaded photo ids and notes returns suggestions for the product form (type, name, category, descriptions, SEO, tags, HS code, food label values or clothing details, variants by pack size or size and colour, photo alt text) plus `warnings`. Nothing is saved; prices, cost, stock, weights, expiry and size charts are never suggested. Ingredients and nutrition are kept only when read from a label photo. The answer is cleaned before it is returned: unknown categories, invalid sizes or colours and HS codes of the wrong kind are dropped. Send `provider` (`GEMINI` or `CLAUDE`) to pick the AI; empty uses `AI_PROVIDER`. `GET` on the same path returns `enabled`, `defaultProvider` and the `providers` set up on the server, for the console's button and AI picker. Off when `AI_PROVIDER=NONE` or no AI key is set; limited to 10 requests a minute per IP and `AI_DRAFT_DAILY_LIMIT` a day. Photos and answers are never logged. |
| CSV | `GET /admin/catalog/products/export` and `POST /admin/catalog/products/import?dryRun=`. One row per variant. The import is all-or-nothing and returns a per-row error report. Products are matched by slug and variants by SKU. Spreadsheet formulas are neutralised on export. The columns are for food; importing over a clothing product keeps its type, clothing details and sizes. |

## Inventory & procurement

| Item | Behaviour |
|---|---|
| Flow | Supplier → purchase order (INR, DRAFT → SENT) → goods receipt (GRN) creates one QC-pending batch per line → QC PASSED makes it sellable; FAILED writes it off as damaged. |
| Sellable stock | `sum(qty_available - qty_reserved)` over batches that are QC-passed, not expired, in an active warehouse, and either have no expiry date or expire on or after *today (IST) + transit days + minimum shelf life*. |
| Expiry | Required on goods receipts for food. Clothing is received without one and never expires. |
| FEFO | Reservations take the batch that expires first. Batches without an expiry date come last, oldest first. |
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

## Payments (PayPal)

Order logic uses only the `PaymentGateway` interface; `PayPalPaymentGateway` implements it with plain
REST calls. Card data never reaches this API.

| Item | Behaviour |
|---|---|
| Who decides | An order becomes `PAID` only after the server has read a `COMPLETED` capture from PayPal and checked its amount, currency and `custom_id`. The browser or app can never mark it paid. |
| Totals | `item_total` = goods at selling prices, `handling` = packaging, `tax_total` = import duties + customs fees + sales tax. PayPal requires `tax_total` to equal the sum of unit tax x quantity, so a line whose tax does not divide evenly is sent as two entries. |
| Stock and money | Before each capture the stock hold is made permanent and the order is marked with a capture token. The hold can expire again only when PayPal has clearly not taken the money. While the result is unknown (`confirming: true`), the order cannot expire, be cancelled or be paid again. |
| Retries | Customers can try again until the deadline. Each new attempt closes the old one (`CANCELLED`, reason `SUPERSEDED`), which can then no longer be captured by this API. |
| Pending | `PAYMENT_PENDING_REVIEW` keeps the stock until PayPal decides. |
| Problems | Wrong amount, currency or reference, a payment after expiry, lost stock, a refund made in PayPal before we recorded the payment, and chargebacks put the order `ON_HOLD`. A duplicate payment only flags the order. Admins get an email, and `GET /admin/payments` shows `orderReviewReason`. **Never ship an `ON_HOLD` order.** |
| Webhooks | The exact body is verified with PayPal, stored once per event id, answered with 200 and processed in the background. Capture events only trigger reading the current state, so late or repeated events are harmless. Failed processing is tried up to 12 times. |
| Refunds | `Idempotency-Key` is required. Requested amounts count towards the limit straight away, under a lock. A full refund returns stock that has not been shipped. Partial refunds never change stock. Refunds made in the PayPal dashboard are imported from webhooks. The reason is shown to the customer. |
| Reconciliation | Every 15 minutes, compares unfinished payments and refunds with PayPal. |
| HTTP | The access token is cached until 60 seconds before it expires. Network errors and 5xx are tried up to 3 times with the same `PayPal-Request-Id`; 4xx never. Timeouts: 5 s to connect, 15 s to read. |
| Outbox | `OrderPaidEvent`, `OrderRefundedEvent` and `OrderReviewRequiredEvent` are saved with the change and delivered at least once, so listeners must accept repeats. Emails are sent from these events. As with all emails here, a failure at the mail server is logged and not tried again. |
| Privacy | Logs contain only PayPal ids, statuses, error names and debug ids. The payer's email is stored and shown only to admins. Stored webhook bodies can contain personal data, so protect database backups. |

An order has two states: `status` says where it is, and `paymentStatus` (`UNPAID`, `PENDING`, `PAID`,
`PARTIALLY_REFUNDED`, `REFUNDED`) says how much money we hold. A partial refund changes only `paymentStatus`.

### Website (PayPal JS SDK)

```js
let key = crypto.randomUUID();                       // keep it when retrying after a 503

paypal.Buttons({
  createOrder: async () => {
    const payment = await api.post(`/orders/${orderId}/paypal/create`, { platform: 'WEB' },
                                   { headers: { 'Idempotency-Key': key } });
    key = crypto.randomUUID();                       // the next attempt is a new payment
    return payment.paypalOrderId;
  },
  onApprove: (data) => api.post(`/orders/${orderId}/paypal/capture`, { paypalOrderId: data.orderID }).then(showState),
  onCancel: (data) => api.post(`/orders/${orderId}/paypal/cancel`, { paypalOrderId: data.orderID }),
}).render('#paypal');
```

`api.post` stands for your own client: it sends the access token and returns the JSON body. Load the SDK with
the **client id** only; the secret must stay on the server. In `showState`, show success only when
`orderStatus` is `PAID`. While `confirming` is true or `orderStatus` is `PAYMENT_PENDING_REVIEW`, keep reading
`GET /orders/{id}/payment-status`. After `422 PAYMENT_DECLINED`, start a new payment; do not call the SDK's
`actions.restart()`, because the declined payment is closed.

### Android (React Native)

1. Call `/paypal/create` with `"platform": "ANDROID"`, save the order id and open `approveUrl` in Custom Tabs.
2. PayPal adds `token` (the PayPal order id) to the return link. Use it only as `paypalOrderId` in
   `/paypal/capture`. Other apps can open your deep link too, so it never proves that a payment was made.
3. On the cancel link call `/paypal/cancel`. If the app is closed midway, read `/payment-status` when it opens.

PayPal's API schema allows any URI as a return URL. Check your custom scheme in the sandbox; if PayPal refuses
it, use verified `https` App Links. No code change is needed.

### PayPal Sandbox testing

1. **REST app:** in the [PayPal Developer Dashboard](https://developer.paypal.com/dashboard/) choose *Sandbox*, open
   *Apps & Credentials* and create a REST app. Copy its client id and secret.
2. **Accounts:** under *Testing Tools → Sandbox Accounts* you need one **Business** (seller, linked to the REST app)
   and one **Personal** (buyer) account. Pay with the Personal account's email and password.
3. **Webhook:** PayPal needs a public `https` address on port 443, so `http://<ip>:8090` does not work.
   - Server: `https://api.<domain>/api/v1/payments/webhook/paypal`
   - Local: run `cloudflared tunnel --url http://localhost:8090` (or `ngrok http 8090`) and add
     `/api/v1/payments/webhook/paypal` to the address it prints.

   In the REST app add a webhook with these events and copy its **Webhook ID**: `CHECKOUT.ORDER.APPROVED`,
   `PAYMENT.CAPTURE.COMPLETED`, `PAYMENT.CAPTURE.PENDING`, `PAYMENT.CAPTURE.DENIED`, `PAYMENT.CAPTURE.DECLINED`,
   `PAYMENT.CAPTURE.REFUNDED` and `PAYMENT.CAPTURE.REVERSED`. Update the webhook when the tunnel address changes.
4. **Settings:** set the `PAYPAL_*` variables and restart. The log says `PayPal payments are enabled (SANDBOX)`.
5. **Test:**

| Test | How | Expected |
|---|---|---|
| Success | Create, approve as the buyer, capture | `PAID`, stock `CONFIRMED`, one confirmation email |
| Webhook only | Approve, but do not call capture | `PAID` after the webhook |
| Cancel | Cancel on the PayPal page, then call cancel | Payment `CANCELLED`; order still payable, then `EXPIRED` |
| Decline | Use PayPal's sandbox card or negative testing for `INSTRUMENT_DECLINED` | `422 PAYMENT_DECLINED`; a new payment works |
| Card | Pay with the *Debit or Credit Card* button | `PAID`. Check this before launch; availability depends on the account and country |
| Refund | `POST /admin/orders/{id}/refunds`, partial and then full | Seen in both sandbox accounts; Payment status `PARTIALLY_REFUNDED`, then `REFUNDED` |
| Dashboard refund | Refund in the sandbox Business account | Listed in `GET /admin/payments` with `requestedBy: PAYPAL` |

**Webhook simulator:** PayPal documents that its simulator's mock events cannot be verified through the
verification API. Our endpoint therefore answers **400 `WEBHOOK_REJECTED`** to them. That is correct and shows that
unverified events are refused. To test processing, use real sandbox payments, and resend their events from the
dashboard's webhook event list to test repeats.

### Going live

Use the credentials and webhook of the **live** REST app, set `https` return URLs, and then set
`PAYPAL_MODE=live` and `PAYMENT_ALLOW_LIVE=true`. First finish or expire all sandbox payments, remove test
products and orders, put the API behind HTTPS, and take one small real payment and refund it.

## Order lifecycle & fulfilment

`PENDING_PAYMENT` → `PAID` → `PROCESSING` → `PACKED` → `SHIPPED` → `IN_TRANSIT` → `CUSTOMS_CLEARANCE` →
`OUT_FOR_DELIVERY` → `DELIVERED`. Side states: `PAYMENT_PENDING_REVIEW`, `EXPIRED`, `CANCELLED`, `ON_HOLD`,
`DELIVERY_FAILED`, `RETURNED_TO_ORIGIN`, `REFUNDED`.

Only `OrderStateMachine` changes a status. It holds the table of allowed changes and records each one in
`order_status_history` with who made it. Tracking may skip steps, because couriers do not report all of them.

| Topic | Rule |
|---|---|
| Cancel | Customers can cancel until the order is packed, admins until it is shipped. One transaction cancels the order, returns the stock and coupon, and saves the refund. PayPal is called after it; reconciliation retries unanswered refunds, and refused ones are flagged with an email to admins. |
| Before the first shipment | Save the exporter details with `PUT /admin/company-settings`. They are printed on documents and are never in code. Have a customs broker check the commercial invoice. |
| Warehouse | Steps 1-8 under "Warehouse: orders" in Swagger: pick (batches first-expiry-first-out), scan, pack, Prior Notice, book, documents, ship, tracking. Batches that can no longer be used are replaced when picking starts. Stock is deducted at handover. |
| FDA Prior Notice | Parcels with food (HS chapters 01-24) cannot be shipped without its confirmation number. Staff file it with FDA themselves. |
| Documents | PDFs of the customer invoice (made once), commercial invoice and packing list. A parcel cannot be shipped if it changed after its documents were made. Customs values add up exactly to what was paid for the goods. |
| Private files | PDFs and issue photos are encrypted (`PrivateFileStore`, AES-256-GCM), because media storage is public. Only endpoints that check permissions return them. **They cannot be read without `DATA_ENCRYPTION_KEY`, so back it up.** |
| Couriers | `ShippingProvider` is the interface. Only `MANUAL` exists: staff enter the air waybill number and tracking link, and record tracking updates. **Not built yet:** a courier API with rates, pickup booking, labels, tracking webhooks and polling. |
| Issue reports | For N days after delivery. Admins approve a refund or a replacement, or reject the report. A replacement is a `RESHIP` parcel that goes through the same warehouse steps and never changes the order's status. |
| Size exchange | Clothing that does not fit is reported as `SIZE_EXCHANGE` with the wanted size (`exchangeVariantId`): another live size of the same product, costing no more than was paid. No photos needed. `POST /admin/issues/{id}/exchange` reserves the new size and creates a `RESHIP` parcel that carries it; the commercial invoice shows the new size, the original value and "Size exchange for <SKU>". There are no refunds for fit, and the store does not ask for the first item back unless the admin's note says so. Store credit is not built yet. |
| Clothing on documents | The fibre content is copied onto the order item and printed in the commercial invoice description, as US customs needs it. FDA Prior Notice is not needed for parcels with only clothing. |
| Corrections | A SUPER_ADMIN can force a status with a reason. It moves no stock or money, cannot cross the handover, and also corrects the parcel. |
| Messages | Order events go through the outbox to the notification module, which queues one row per channel with a unique key, so each email or push is sent once even when an event is delivered twice. |

## Notifications, reviews & engagement

| Topic | Rule |
|---|---|
| Channels | Email (SMTP or Amazon SES), push (Firebase Cloud Messaging HTTP v1, no SDK), SMS (Twilio, optional) and the in-app list behind the bell icon. Push and SMS stay off until their credentials are set. |
| Queue | `notifications` holds every message: channel, template, status (`PENDING`, `SENDING`, `SENT`, `FAILED`, `SKIPPED`), attempts, last error. It is sent right after the change commits; a job every 30 s retries with exponential backoff (30 s doubling to 1 h, 6 attempts). Content is encrypted and deleted once sent; rows are deleted after 180 days. Admins see failures in `GET /admin/notifications` and resend with `POST …/retry`. |
| Templates | `templates/email/*.html` (Thymeleaf): OTP, welcome, order confirmed, payment failed, shipped (tracking link), out for delivery, delivered (review links), cancelled, refund issued, issue report update, back in stock, cart reminder. Logo and colours come from `BRAND_*`. |
| Consent | Order and account emails are always sent. Marketing email (cart reminders) needs `marketingOptIn`, carries an unsubscribe link, a `List-Unsubscribe` header and the postal address from company settings (CAN-SPAM); without company settings it is not sent. The storefront page `/unsubscribe?token=` calls `POST /public/notifications/unsubscribe`. Push and SMS choices are in `/me/notification-preferences`. |
| Reviews | Only customers with a `DELIVERED` order containing the product, one review per product, 1-5 stars, title, text, up to 5 photos (encrypted like issue photos). Every new or edited review is `PENDING` until an admin approves it; only approved reviews are public and counted in `rating` on product cards and pages. |
| Back in stock | Customers subscribe to an out-of-stock variant. When a QC-passed batch or a positive adjustment makes it available, everyone waiting is told once (email, push, in-app). |
| Cart reminder | Every 30 min, carts of signed-in customers with marketing consent, untouched for 6-72 h, get one email per change of the cart. |

## Admin dashboard, reports, audit & settings

| Topic | Rule |
|---|---|
| Dashboard | `GET /admin/dashboard?range=TODAY\|LAST_7_DAYS\|LAST_30_DAYS\|THIS_MONTH\|LAST_MONTH\|CUSTOM&from&to`. Revenue, orders, AOV and orders by state count orders by the day they were **paid**; conversion and orders by status count orders by the day they were **placed**. Days are in `REPORT_TIME_ZONE`. Stock warnings and open issues are "now". Answers are cached for 60 s. |
| Reports | `GET /admin/reports/{report}` (JSON) and `/admin/reports/{report}/export?format=CSV\|XLSX`: `sales`, `product-sales`, `inventory-valuation` (INR at batch cost, now), `gross-margin`, `coupon-usage`, `shipping-cost`, `refunds`, `gst-export` (per shipped line, value as on the commercial invoice, IGST 0 under LUT). At most 50,000 rows and 366 days per report. |
| Exchange rates | `/admin/exchange-rates`: INR per USD from an effective date. Used only for gross margin, INR courier bills and the GST register; never for prices or invoices. A report that needs a missing rate answers 422 `EXCHANGE_RATE_MISSING`. |
| Courier bills | `PUT /warehouse/shipments/{id}/cost` (USD or INR) feeds the shipping cost report. |
| Audit log | Every insert, update and (soft) delete by a signed-in staff member of products, variants, prices, categories, coupons, tax/duty/shipping rates, stock batches and adjustments, suppliers, purchase orders, orders, shipments, refunds, issues, reviews, users (roles too) and settings is written to `audit_logs` in the same transaction: field-level before/after (secrets masked as `***`), actor, IP, user agent, request path and trace id. Customer actions and background jobs are not logged. Search: `GET /admin/audit-logs`. Add `@AuditTrail` to audit a new entity. |
| Store settings | `/admin/store-settings`: minimum order, free-shipping threshold, stock hold time (5-120 min) and support email/WhatsApp. Until saved, the env defaults apply. Changes reach checkout within a second on this server. The storefront reads `GET /public/store`. |
| Pages | `/admin/pages/{slug}` for `about`, `shipping-policy`, `refund-policy`, `privacy-policy`, `terms`, in Markdown. Public once published: `GET /public/pages`, `GET /public/pages/{slug}`. Render Markdown without raw HTML. |
| SUPPORT role | Reads orders, customers, issue reports and photos, adds order notes, and decides issue reports (refund up to what is refundable, replacement, reject). Cannot cancel orders, refund orders directly, see payments, reports, the dashboard or settings. |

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
├── notification/      queue, dispatcher, email (SMTP/SES), push (FCM), SMS (Twilio), in-app, preferences
├── review/            product reviews, photos, moderation, ratings
├── stockalert/        back-in-stock subscriptions
├── common/            shared building blocks
│   ├── domain/        BaseEntity (id, publicId, audit columns, @Version)
│   ├── money/         Money value object (minor units + ISO-4217 currency)
│   ├── error/         ErrorCode, ApiException family, ProblemDetailFactory, GlobalExceptionHandler
│   ├── web/           PageResponse, ApiResponse, ApiPaths, HttpHeaderNames
│   ├── tracing/       RequestTraceFilter (X-Request-Id → MDC traceId)
│   ├── outbox/        events saved with the change and delivered by a job
│   └── idempotency/   Idempotency-Key storage for orders
├── config/            AppProperties, Clock, JPA auditing, cache, OpenAPI
├── security/          SecurityConfig, CORS, roles, auditor, 401/403 problem writer
├── cart/              user and guest carts, merge, wishlist
├── pricing/           price breakdown, coupons, import duties, sales tax
├── shipping/          parcel weights, zones, rates, fulfilment, parcels, tracking, ShippingProvider
├── order/             checkout preview, orders, state machine, history, cancellation, admin tools
├── payment/           PaymentGateway, PayPal, captures, refunds, webhooks, reconciliation
├── company/           exporter details for invoices
├── document/          invoice, commercial invoice and packing list PDFs
├── issue/             reports of damaged, wrong or missing items
├── audit/             Hibernate listener writing staff changes to audit_logs, search API
├── report/            dashboard, reports (CSV/XLSX via Apache POI), exchange rates
├── settings/          store settings, public store info
├── cms/               static pages (about, policies, terms)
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
- `POST /orders`, starting a payment and refunds need an `Idempotency-Key` header. It is stored in
  `idempotency_keys`, `payments` and `refunds`. Capture and cancel are safe to repeat without one.
- Never call an external service inside a database transaction.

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
