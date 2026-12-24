#### 6.1 E2E-02-b: unknown username (exact acceptance)

| Item | Requirement |
| --- | --- |
| Backend | Real frontend and real backend with PostgreSQL. No `route.fulfill`, no mocked response. |
| Role and data | Anonymous user; no account is needed. Username `e2e-unknown-<runId>`, which must not exist (G-05); password any non-empty dummy value, for example `Wrong-Pass-1`. No real password in the test or report (G-08). |
| Steps | 1. Open the app root `/` (MvpApp, not AuthDemo). 2. `getByLabel('E-posta veya Kullanıcı Adı', { exact: true })` → fill the username. 3. `getByLabel('Şifre', { exact: true })` → fill the password. 4. Press Enter in the password field. 5. Wait for the login response. |
| API | Exactly **1** `POST /api/v1/auth/login` with JSON body keys exactly `username` and `password`. Response **401**, `Content-Type: application/json`, `Cache-Control: no-store`, body keys exactly `code`, `message`, `details`, `requestId` with `code` = `UNAUTHENTICATED`, `message` = `Authentication is required`, `details` = `[]`, `requestId` a UUID. No `accessToken`. **0** other `/api/v1` requests during the case. |
| UI | Exactly one `getByRole('alert')` with exact text "Geçersiz kullanıcı adı/e-posta veya şifre." (the text "Giriş başarısız." must not be visible). Both fields: `aria-invalid="true"` and `toHaveAccessibleDescription('Geçersiz kullanıcı adı/e-posta veya şifre.')`. Submit button text "Giriş Yap" with `aria-disabled="false"`; form `aria-busy="false"`. No other status text: the only `role="status"` region is the empty LoginView submission status. Typed username kept; URL unchanged; no navigation and no session bar ("Oturum bilgisi" heading absent). |
| PASS | Every API and UI line above holds in one run with `retries: 0` (G-03). |
| FAIL | Any other status code; a 200 or a token; more than one login request; any other `/api/v1` request; a missing, different or second alert; a visible server message or "Giriş başarısız."; `aria-invalid` not `true` or description not linked; the session bar appears. A 5xx or network error is FAIL (environment), never PASS. |

Observed on `f50d76f` with the local QA stack on 2026-12-20 (diagnostic, not acceptance evidence): every line above held.

#### 6.2 E2E-02-d: double submit while pending (exact acceptance)

| Item | Requirement |
| --- | --- |
| Backend | Real frontend and real backend. To make the pending window deterministic, the test **holds** the login request with `page.route('**/api/v1/auth/login', …)` and releases it with `route.continue()` once the pending checks are done. `route.fulfill()` or `route.abort()` is not allowed: the response must come from the real backend. No `waitForTimeout` (G-06). |
| Role and data | Same as §6.1 (anonymous, unknown username `e2e-unknown-<runId>`). The case asserts single-flight, not login success, so no account is needed. |
| Steps | 1. Fill both fields as in §6.1. 2. Press Enter (request 1 is held). 3. While held: press Enter again, click the submit button once, and try to type one character into the password field. 4. Run the pending checks. 5. Release the request. 6. Wait for the alert. |
| API | Exactly **1** `POST /api/v1/auth/login` seen by the browser over the whole case, also after the release. The single response is 401 as in §6.1. |
| UI while pending | Button text "Giriş yapılıyor..." and `aria-disabled="true"` (not `disabled`, so do not use `toBeDisabled()`); form `aria-busy="true"`; status region (filtered by text) "Giriş isteği işleniyor."; both fields `readOnly` and `aria-disabled="true"`; field values unchanged (password length unchanged after the typing attempt); no alert visible. |
| UI after release | Same final state as §6.1: one alert, button "Giriş Yap" with `aria-disabled="false"`, form `aria-busy="false"`, status region empty, fields editable again with values kept. |
| PASS | All lines hold in one run with `retries: 0`. |
| FAIL | A second login request; any field value changed while pending; the button or form not marked busy; the busy state never ends; any alert while pending; any mocked or aborted response. |

Observed on `f50d76f` with the local QA stack on 2026-12-20, holding the request in the page (diagnostic, not acceptance evidence): one request, busy state and readOnly fields as above, final state as in §6.1.
