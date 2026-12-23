# BP Monitor

Record blood pressure readings against schedules; mobile-first, single page. Spring Boot 3.5 + H2 (file database) backend,
React + Vite frontend. Accounts, passwords, email verification and password reset live at the shared carle7.com identity provider
(Keycloak, the `carle7-auth` repo); BP Monitor logs in with OpenID Connect and keeps its own profile (date of birth, gender,
time zone) and readings, keyed by the provider's account id. The original request is in
[docs/original-spec.md](docs/original-spec.md).

## Run locally

Three scripts (run each in its own terminal, Git Bash) start everything:

```
./dev-idp.sh        # dev identity provider (needs Docker Desktop): Keycloak :8180, Mailpit :8025. Also: stop | status | reset | logs
./dev-backend.sh    # backend on :8082, logging in through the dev IdP; reminder links are also written to the log; also the H2 database console
./dev-frontend.sh   # Vite dev server on :5175 (proxies /bp-monitor/api to the backend) -> https://localhost:5175/bp-monitor/
```

**Swagger UI (dev only):** `dev-backend.sh` also turns on the API docs (`SWAGGER=true`) and prints the address:
`https://localhost:5175/bp-monitor/swagger-ui.html` (through Vite, so "Try it out" shares your login: log in to the app first, in the same
browser). The backend serves it directly too, at `https://localhost:8082/swagger-ui.html`, but without your session cookie, so only for browsing.
GET calls work as you; for POST/PUT/DELETE copy the `XSRF-TOKEN` cookie value into the `X-XSRF-TOKEN` header. Off unless `SWAGGER=true`,
which the Docker setup never sets.

**H2 console (dev only):** `dev-backend.sh` turns it on (`H2_CONSOLE=true`) and prints its address, `https://localhost:8082/h2-console`
(`http://` if there is no dev certificate). Log in with JDBC URL `jdbc:h2:file:./data/bpmonitor`, user `sa`, no password. It only
answers to the local machine, and it is off unless `H2_CONSOLE=true`, which the Docker setup never sets. It shares the app's database
file, so use it while the backend is running, not alongside a second process on the same file.


The dev realm (from `carle7-auth`) has test users, all with password `dev-password-1`: `bob@carle7.test` has no BP Monitor profile
yet, so he gets the first-time page; `alice@carle7.test` and `admin@carle7.test` also exist. New accounts can be registered: the
verification and password-reset emails land in Mailpit at http://localhost:8025. Keycloak's admin console is http://localhost:8180/admin/
(admin / admin). `./dev-idp.sh reset` returns the IdP to just those users. The backend's defaults already point at the dev IdP
(`OIDC_ISSUER`, `OIDC_CLIENT_SECRET`), so nothing needs configuring. Ports 5175 and 8082 are fixed: they are the redirect URIs the dev
`bp-monitor` client allows, and the scripts stop with a message if one is taken. The login pages' look is the theme in
`carle7-auth/themes/bp-monitor` (edit the files and refresh; no restart).

Without a certificate in `certs/` the scripts use plain http instead of https. Environment variables you set still win (for
example `APP_BASE_URL`, see the phone/LAN section below).

The email links default to https://localhost:5175/bp-monitor (override with `APP_BASE_URL`). If the dev certificate is in `certs/` (copy from portfolio_tracker) run the backend without `SSL_ENABLED=false`/`COOKIE_SECURE=false`, and the Vite dev server then serves HTTPS and proxies to the HTTPS backend (open https://localhost:5175/bp-monitor/). Without certs, use the HTTP commands above and `BACKEND_URL=http://localhost:8082 npm run dev`.

Real emails: put the Resend API key as `resend.api.key=...` in `src/main/resources/bp-monitor-secret.properties` (git-ignored),
or set `MAIL_PASSWORD`. On Windows Git Bash, a hand-typed backend command needs `MSYS2_ENV_CONV_EXCL=APP_BASE_PATH` in front (not `MSYS_NO_PATHCONV`, which breaks `mvnw`) so `/bp-monitor` isn't
rewritten into a file path. Tests: `./mvnw test`.

## Notes
- "Missing"/"pending" and reminders use the time zone of the user's browser, stored on the user and kept in step on each visit.
- A reading is Missing once the *next* reading is due; the last reading of a day waits for the next day's first reading, and the
  schedule's last reading is missing once its day ends.
- Highest/lowest highlighting ranks individual readings by systolic + diastolic (the same order as their average).
- A schedule can exclude the highest and lowest readings (one of each, as highlighted: the earliest if several tie) from its per-time and overall
  averages; the page and the emailed results say so.
- Reminder emails link to `/?schedule=ID&date=…&slot=N` (opens the entry box, after login if needed) and `/reminders-off?token=…`.
- A logged-out visitor is redirected straight to the identity provider (no app login page). `/login` only shows "You are logged out" after logout and "Login failed" after a failed callback, and never redirects by itself, so a persistent failure cannot loop.
- Login: the SPA sends the browser to `/api/auth/login` (optionally `?returnTo=/path` and `&register=1` for the registration form),
  which redirects to the identity provider (authorization code + PKCE) and back to `/api/auth/oauth2/callback/keycloak`. The first time
  someone arrives with no profile (`pendingProfile` in `/api/auth/status`) the SPA shows `/welcome`, which posts to `/api/me/profile`.
  Logout ends the provider's session too (the SPA navigates to the `logoutUrl` that `POST /api/auth/logout` returns).
- An existing local user (from before the shared login) is linked to the account on first login by *verified* email; their old
  password is not carried over. `external_id` on `app_user` is the link; the old `password_hash` column is unused (and NOT NULL in
  existing databases, so new rows get a placeholder) and the old `auth_token` table is no longer used.
- Deploy: `docker-compose.yml` follows wordwang's (H2 on a volume, caddy alias `bp-monitor` on the `carle7-edge` network; the edge
  routes `/bp-monitor`). It needs `BP_MONITOR_CLIENT_SECRET` in `.env` (copy it from carle7-auth's `.env` on the server) and the
  identity provider reachable at `OIDC_ISSUER` (default https://auth.carle7.com/realms/carle7). The Keycloak client's redirect URIs
  must include `<APP_BASE_URL>/*`.

## Opening the dev site from a phone (LAN)
Vite listens on every interface. For `https://<LAN IP>:5175/bp-monitor/` the dev certificate must include that IP, so create
`certs/dev-cert.pem` / `certs/dev-key.pem` (used instead of the localhost cert when present; change the IP to yours):
```
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 825 -keyout certs/dev-key.pem -out certs/dev-cert.pem \
  -subj "/CN=bp-monitor-dev" -addext "subjectAltName=DNS:localhost,IP:127.0.0.1,IP:::1,IP:192.168.68.81"
```
The phone still shows a self-signed-certificate warning: accept it once. Windows Firewall must allow inbound TCP 5175. For links in
emails to open on the phone, start the backend with `APP_BASE_URL=https://192.168.68.81:5175/bp-monitor`.
