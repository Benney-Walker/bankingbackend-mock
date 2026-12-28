# bankingbackend-mock

A stand-in for the Penco credit union backend (`bankingbackend`) for testing the Cash Client apps. It answers all 77 of bankingbackend's endpoints with the same paths, request and response JSON, status codes, role rules and error body, but keeps everything in memory, seeded with fake data. No database, RabbitMQ, R2, Textract or SMS. It also fakes the Bynex Labs company backend's device setup, so the apps' setup-code flow can be tested end to end.

Changes you make (payments, submissions, new members, loans…) are remembered until the mock restarts or you call `POST /mock/v1/reset`. Restarting brings back the same seed: same IDs, account numbers and logins.

Follows bankingbackend `master` `ab8a7f1` (28 December 2026) and the company backend's device setup on BrandSite `master` (`8a8bc58`, its PRs #1 and #2). Spring Boot 4.1.2 and Java 17, like bankingbackend.

## Run it

```bash
./mvnw spring-boot:run          # port 8080; PORT=9000 ./mvnw spring-boot:run for another
```

- Collector app: `--dart-define=API_BASE_URL=http://10.0.2.2:8080` (Android emulator) or `http://<your PC's LAN IP>:8080` (phone on the same Wi-Fi). This skips the setup screen.
- Desktop app: `--dart-define=API_BASE_URL=http://localhost:8080`.
- To test the setup-code flow instead, see "Fake company backend" below.
- `GET /mock/v1/info` lists the logins, setup code and public key.

## The contract it follows

- **Paths:** everything under `/api/v1/<resource>`; state changes are `PATCH …/status` with `{ status, reason }`. The full table is bankingbackend's README.
- **Creates** answer 201 with the record and a `Location` header (a path, no host) that reads it back. Resending a request already recorded (the same idempotency key, or submitting a day that's waiting) answers 200 with the first record and no `Location`. **Changes** answer 200 with the changed record.
- **Errors:** `{ timestamp (UTC, "Z"), status, error, message, path, code }`, with the same `code` from `ErrorCode` that bankingbackend gives for the same refusal. Validation failures (400) have no `code`, and their `message` is a field → message map.
- **Role:** MANAGER (was ADMINISTRATOR). Staff IDs are `PC` and a number (`PC900100`); staff and branch names are stored in capitals, as bankingbackend does.
- **Managers only:** besides bankingbackend's other manager rules, editing staff (`PUT /api/v1/staff/{id}`, `…/roles`, `PATCH …/status`) and saving the financial settings.
- **KYC review:** managers any member; agents their own branch's members (review list, records, images, approve and reject); another branch's member is 403 `MEMBER_NOT_IN_YOUR_BRANCH`. Uploads go straight to `MANUAL_REVIEW`, as in bankingbackend.
- **Members:** search takes an optional `branchId` (agents only their own, else 403 `OTHER_BRANCH_NOT_ALLOWED`). Member details carry `branchId`, `branchName` and `limitedView`; an agent opening another branch's member gets no date of birth, address, occupation or registered-by.
- **Optional idempotency keys** on `POST /api/v1/members` and `POST /api/v1/loan-applications`: a resend answers 200 with the first record; the same key for a different request is 409 `IDEMPOTENCY_KEY_REUSED`.
- **Financial settings:** `GET /api/v1/financial-settings` (managers and agents) and `PUT` (managers, with the version last read; 409 `SETTINGS_CHANGED` if it moved). Until a manager has saved them, every change except sign-in, provisioning, staff, branches and the settings themselves gets 409 `FINANCIAL_SETTINGS_NOT_SET`; reads always work.

## Seeded logins

Every account's password is `Password@123` (`mock.staff-password`). Names are stored in capitals.

| Staff ID | Name | Role | Branch | Notes |
|---|---|---|---|---|
| PC900100 | AMA SERWAA MENSAH | MANAGER | TARKWA (main) | |
| PC900101 | KWAME BOATENG | AGENT | TARKWA | Approves Tarkwa submissions |
| PC900102 | KOFI ASANTE | COLLECTOR | TARKWA | 6 days of approved history, 2 payments earlier today |
| PC900103 | YAW DARKO | COLLECTOR | TARKWA | No history: a clean day |
| PC900104 | EFUA OWUSU | AGENT | TAKORADI | |
| PC900105 | ABENA QUAYE | COLLECTOR | TAKORADI | 2 days of history |
| PC900106 | KOJO ANNAN | COLLECTOR | TARKWA | INACTIVE: sign-in gets 401 |

A collector's first sign-in registers the `deviceId` it sends; another phone then gets 403 `OTHER_PHONE_REGISTERED` until the branch's agent or a manager releases it (`DELETE /api/v1/collectors/{staffId}/device`).

## Seeded members and what they test

Tarkwa: 9 active members with a first deposit. Eight have a savings account; Kojo Badu has a current account, so only his shares account is on the collector list. Plus:

| Member | Tests |
|---|---|
| Esi Nkrumah | Active, no first deposit: collector payment gets 409 `FIRST_DEPOSIT_AT_OFFICE` |
| Fiifi Arthur | Savings account FROZEN: payment gets 409 `ACCOUNT_NOT_ACTIVE` (not on the collector list) |
| Abenaa Ofori | PENDING, KYC in manual review: a manager can approve it |
| Dzifa Amegashie | PENDING, KYC rejected: the registering agent (PC900101) can upload again |
| Selorm Agbeko | PENDING, no KYC yet |

Takoradi: 3 active members and 1 in manual review. Typing a Takoradi account number in the Tarkwa collector app gets 403 `MEMBER_NOT_IN_YOUR_BRANCH`.

Also seeded: 3 loan products (one inactive), an active loan for Akosua Frimpong with an overdue installment, a pending and a rejected loan application, a pending member update request, and the financial settings, already saved, at the values bankingbackend seeded before 28 December (first-deposit shares GHS 50, minimum first deposit GHS 100, withdrawal fee GHS 2 flat, minimum balance GHS 20, daily limit GHS 10,000, 3 months before a loan).

## How it differs from bankingbackend

- **No database or outside services.** No SMS is sent; nothing goes to RabbitMQ.
- **Password reset code** is always `123456` (`mock.password-reset-code`).
- **Accounts open at once.** Add-member answers with an empty `accounts` list, as bankingbackend does (its queue opens them after the commit); the mock has already opened them, so the next read shows them.
- **KYC:** seeded members without an uploaded file show a drawn placeholder ID card.
- **Financial settings start saved** at bankingbackend's earlier values (listed above), because the seed holds history made under them. A new bankingbackend starts them empty; `POST /mock/v1/financial-settings/empty` does the same in the mock, to try the 409 `FINANCIAL_SETTINGS_NOT_SET` path, until a manager saves them.
- **PDFs** (statements and reports) carry the same figures as plain text lines, not the JasperReports layout.
- **Trial balance** is worked out from the transactions with the working posting rules; no journal is stored.
- **No scheduled jobs:** loan installments aren't taken daily, and old location points and audit entries aren't cleaned up.
- **Provisioning setup** (`POST /api/v1/provisioning/setup`, key `mock.provisioning-api-key`): the seed already has a manager, so after the key and body checks it answers 201 `{ staffId: "PC900100", jobId, alreadyProvisioned: true }`.
- **Service-status commands** (`PUT /api/v1/provisioning/service-status`) are checked as bankingbackend checks them, with `mock.company.signing-public-key` as the company key and `mock.company.backend-base-url` as the address `aud` must name (bankingbackend's `PUBLIC_BASE_URL`).
- **Paged lists** return the same JSON as Spring Data's `PagedModel` (`content` and `page`) without Spring Data.

## Fake company backend (device setup)

The mock also serves the company backend's app API, on BrandSite's paths, for one credit union, "Penco Credit Union (Mock)":

| Endpoint | Notes |
|---|---|
| `POST /api/v1/device-registrations` | `{ appId, deviceId, deviceName, platform }` → `{ registrationToken }`, valid 10 minutes |
| `POST /api/v1/device-activations` | Setup code `K7MQ-3XWP-9HDA` (case, spaces and dashes ignored) → `{ config }` |
| `POST /api/v1/device-status-checks` | `{ status: ACTIVE \| RELEASED \| SUSPENDED, updatedConfig }` |
| `GET /api/v1/config-public-key` | The mock's test key |

Errors carry the company backend's codes: `INVALID_SETUP_CODE` (400), `INVALID_REGISTRATION_TOKEN` (401), `CREDIT_UNION_INACTIVE` (403), `INVALID_CONFIG` (401). There's only one credit union, so `DEVICE_ALREADY_TIED` never happens. After `POST /mock/v1/reset` the company side has no record of earlier setups, so their status checks get 401 `INVALID_CONFIG`.

The signed config points the app at `mock.company.backend-base-url` (default `http://10.0.2.2:8080`) and carries the password reset website as `passwordResetUrl` (`mock.company.password-reset-url`, default `http://localhost:5173/password-reset`; left out when empty), as BrandSite PR #2 does. To use it from the collector app, build with `--dart-define=COMPANY_BACKEND_URL=http://10.0.2.2:8080` and put the mock's raw public key, `Y9uQ/d9ftiGpLdkgrbyJkcBHnyNJKUn/Pg/+yzW/MNw=`, in `ConfigSigningKey.rawBase64` for that test build only. It's a test key; never ship it.

## Mock-only control endpoints

Open without a token and never suspended. bankingbackend has none of these.

| Endpoint | Does |
|---|---|
| `GET /mock/v1/info` | Logins, setup code, public key, counts |
| `POST /mock/v1/reset` | Back to the seed (forgets every change, session and device setup) |
| `POST /mock/v1/service-status` `{"status": "SUSPENDED", "reason": "…"}` | Suspends or reactivates the credit union without a signed command: every API call gets 403 `SERVICE_SUSPENDED`, status checks say SUSPENDED |
| `POST /mock/v1/devices/{deviceId}/release` | What a Bynex Labs release does: the next status check says RELEASED |
| `POST /mock/v1/financial-settings/empty` | Empties the financial settings as a new credit union starts (numbers 0, fee choices null, `configured: false`), until a manager saves them |

## Settings

All in `application.properties` as `mock.*`, each overridable by an environment variable (names there). They're test values; none are secrets.

## Code layout

`controller` (the same 11 controllers and paths as bankingbackend, plus `CompanyDevicesController` and `MockControlController`), `service` (the rules, in memory), `store` (records, the in-memory store and the seed), `DTO` / `constant` / `exception` (copied from bankingbackend; the entity-mapping methods removed), `security`, `config`, `util`. One type per file throughout.

## Tests and build check

`./mvnw test` runs a context check, `CollectorDayFlowTest` (location, payment, resend, day summary, submit, submit again, approve) and `FinancialSettingsFlowTest` (the version check, emptying and the first save). Every push runs `.github/workflows/build.yml` on GitHub Actions: the tests, the jar build, and a start of the jar with a manager sign-in.
