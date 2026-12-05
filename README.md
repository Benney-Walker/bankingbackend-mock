# bankingbackend-mock

A stand-in for the Penco credit union backend (`bankingbackend`) for testing the Cash Client apps. It answers all 73 of bankingbackend's endpoints with the same paths, request and response JSON, role rules and error body, but keeps everything in memory, seeded with fake data. No database, RabbitMQ, R2, Textract or SMS. It also fakes the Bynex Labs company backend's device setup, so the apps' setup-code flow can be tested end to end.

Changes you make (payments, submissions, new members, loans…) are remembered until the mock restarts or you call `POST /mock/v1/reset`. Restarting brings back the same seed: same IDs, account numbers and logins.

Copied from bankingbackend `master` `496a0b3` plus `claude/service-status` (`9606951`, PR #18). Spring Boot 4.1.2 and Java 17, like bankingbackend.

## Run it

```bash
./mvnw spring-boot:run          # port 8080; PORT=9000 ./mvnw spring-boot:run for another
```

- Collector app: `--dart-define=API_BASE_URL=http://10.0.2.2:8080` (Android emulator) or `http://<your PC's LAN IP>:8080` (phone on the same Wi-Fi). This skips the setup screen.
- To test the setup-code flow instead, see "Fake company backend" below.
- `GET /mock/v1/info` lists the logins, setup code and public key.

## Seeded logins

Every account's password is `Password@123` (`mock.staff-password`).

| Staff ID | Name | Role | Branch | Notes |
|---|---|---|---|---|
| 900100 | Ama Serwaa Mensah | ADMINISTRATOR | Tarkwa (main) | |
| 900101 | Kwame Boateng | AGENT | Tarkwa | Approves Tarkwa submissions |
| 900102 | Kofi Asante | COLLECTOR | Tarkwa | 6 days of approved history, 2 payments earlier today |
| 900103 | Yaw Darko | COLLECTOR | Tarkwa | No history: a clean day |
| 900104 | Efua Owusu | AGENT | Takoradi | |
| 900105 | Abena Quaye | COLLECTOR | Takoradi | 2 days of history |
| 900106 | Kojo Annan | COLLECTOR | Tarkwa | INACTIVE: sign-in gets 401 |

A collector's first sign-in registers the `deviceId` it sends; another phone then gets 403 until an agent or administrator releases it (`POST /api/staff/v1/collectors/{staffId}/release-device`).

## Seeded members and what they test

Tarkwa: 9 active members with a first deposit. Eight have a savings account; Kojo Badu has a current account, so only his shares account is on the collector list. Plus:

| Member | Tests |
|---|---|
| Esi Nkrumah | Active, no first deposit: collector payment gets 409 "first deposit must be made at the office" |
| Fiifi Arthur | Savings account FROZEN: payment gets 409 "Account … is not active" (not on the collector list) |
| Abenaa Ofori | PENDING, KYC in manual review: an administrator can approve it |
| Dzifa Amegashie | PENDING, KYC rejected: the registering agent (900101) can upload again |
| Selorm Agbeko | PENDING, no KYC yet |

Takoradi: 3 active members and 1 in manual review. Typing a Takoradi account number in the Tarkwa collector app gets 403 "This member isn't in your branch".

Also seeded: 3 loan products (one inactive), an active loan for Akosua Frimpong with an overdue installment, a pending and a rejected loan application, a pending member update request, and the financial settings bankingbackend seeds (first-deposit shares GHS 50, minimum first deposit GHS 100, withdrawal fee GHS 2 flat, minimum balance GHS 20, daily limit GHS 10,000, 3 months before a loan).

## How it differs from bankingbackend

- **No database or outside services.** No SMS is sent; nothing goes to RabbitMQ.
- **Password reset code** is always `123456` (`mock.password-reset-code`).
- **KYC:** no OCR runs, so every upload waits in manual review. Seeded members without an uploaded file show a drawn placeholder ID card.
- **PDFs** (statements and reports) carry the same figures as plain text lines, not the JasperReports layout.
- **Trial balance** is worked out from the transactions with the roadmap's draft posting rules; no journal is stored.
- **No scheduled jobs:** loan installments aren't taken daily, and old location points and audit entries aren't cleaned up.
- **First administrator:** the seed already has an administrator, so `POST /api/provisioning/v1/first-administrator` answers 409 `ALREADY_PROVISIONED` (after the key and body checks). The key is `mock.provisioning-api-key`.
- **Service-status commands** are checked as bankingbackend checks them except the audience (`aud`), since the mock has no public base URL. They're verified with `mock.company.signing-public-key`.
- **Paged lists** return the same JSON as Spring Data's `PagedModel` (`content` and `page`) without Spring Data.

## Fake company backend (device setup)

The mock also serves the company backend's app API ("Company Backend doc", Part 3) for one credit union, "Penco Credit Union (Mock)":

| Endpoint | Notes |
|---|---|
| `POST /api/v1/provisioning/devices/register` | Token valid 10 minutes |
| `POST /api/v1/provisioning/devices/activate` | Setup code `K7MQ-3XWP-9HDA` (case, spaces and dashes ignored) |
| `POST /api/v1/provisioning/devices/status` | ACTIVE, RELEASED or SUSPENDED |
| `GET /api/v1/provisioning/public-key` | The mock's test key |

The signed config points the app at `mock.company.backend-base-url` (default `http://10.0.2.2:8080`). To use it from the collector app, build with `--dart-define=COMPANY_BACKEND_URL=http://10.0.2.2:8080` and put the mock's raw public key, `Y9uQ/d9ftiGpLdkgrbyJkcBHnyNJKUn/Pg/+yzW/MNw=`, in `ConfigSigningKey.rawBase64` for that test build only. It's a test key; never ship it.

## Mock-only control endpoints

Open without a token and never suspended. bankingbackend has none of these.

| Endpoint | Does |
|---|---|
| `GET /mock/v1/info` | Logins, setup code, public key, counts |
| `POST /mock/v1/reset` | Back to the seed (forgets every change, session and device setup) |
| `POST /mock/v1/service-status` `{"status": "SUSPENDED", "reason": "…"}` | Suspends or reactivates the credit union: every API call gets 403 `SERVICE_SUSPENDED`, status checks say SUSPENDED |
| `POST /mock/v1/devices/{deviceId}/release` | What a Bynex Labs release does: the next status check says RELEASED |

## Settings

All in `application.properties` as `mock.*`, each overridable by an environment variable (names there). They're test values; none are secrets.

## Code layout

`controller` (same classes and paths as bankingbackend, plus the company and mock controllers), `service` (the rules, in memory), `store` (records, the in-memory store and the seed), `DTO` / `enums` / `exception` (copied from bankingbackend; the entity-mapping methods removed), `security`, `config`, `util`. One type per file throughout.

## Tests

`./mvnw test` runs a context check and `CollectorDayFlowTest` (location, payment, replay, day summary, submit, approve).
