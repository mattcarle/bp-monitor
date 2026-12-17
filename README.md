# BP Monitor

Record blood pressure readings against schedules; mobile-first, single page. Spring Boot 3.5 + H2 (file database) backend,
React + Vite frontend. Sign-in (self-registration with email verification, password reset) is copied from `portfolio_tracker`,
without the admin role. The original request is in [docs/original-spec.md](docs/original-spec.md).

## Run locally

```
# backend (http, port 8082); MAIL_LOG_LINKS=true also writes email links to the log
SSL_ENABLED=false COOKIE_SECURE=false APP_BASE_PATH=/bp-monitor APP_BASE_URL=http://localhost:5174/bp-monitor \
  MAIL_LOG_LINKS=true ./mvnw spring-boot:run
# frontend (port 5174, proxies /bp-monitor/api to the backend)
cd frontend && npm install && npm run dev      # open http://localhost:5174/bp-monitor/
```

The email links default to https://localhost:5174/bp-monitor (override with `APP_BASE_URL`). If the dev certificate is in `certs/` (copy from portfolio_tracker) run the backend without `SSL_ENABLED=false`/`COOKIE_SECURE=false`, and the Vite dev server then serves HTTPS and proxies to the HTTPS backend (open https://localhost:5174/bp-monitor/). Without certs, use the HTTP commands above and `BACKEND_URL=http://localhost:8082 npm run dev`.

Real emails: put the Resend API key as `resend.api.key=...` in `src/main/resources/bp-monitor-secret.properties` (git-ignored),
or set `MAIL_PASSWORD`. On Windows Git Bash, prefix the backend command with `MSYS_NO_PATHCONV=1` so `/bp-monitor` isn't
rewritten into a file path. Tests: `./mvnw test`.

## Notes
- "Missing"/"pending" and reminders use the time zone of the user's browser, stored on the user and kept in step on each visit.
- A reading is Missing once the *next* reading is due; the last reading of a day waits for the next day's first reading, and the
  schedule's last reading is missing once its day ends.
- Highest/lowest highlighting ranks individual readings by systolic + diastolic (the same order as their average).
- Reminder emails link to `/?schedule=ID&date=…&slot=N` (opens the entry box, after login if needed) and `/reminders-off?token=…`.
- Deploy: `docker-compose.yml` follows wordwang's (H2 on a volume, caddy alias `bp-monitor` on the `carle7-edge` network). The edge
  proxy still needs a `/bp-monitor` route to `bp-monitor:80` in carle7-edge's Caddyfile.

## Opening the dev site from a phone (LAN)
Vite listens on every interface. For `https://<LAN IP>:5174/bp-monitor/` the dev certificate must include that IP, so create
`certs/dev-cert.pem` / `certs/dev-key.pem` (used instead of the localhost cert when present; change the IP to yours):
```
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 825 -keyout certs/dev-key.pem -out certs/dev-cert.pem \
  -subj "/CN=bp-monitor-dev" -addext "subjectAltName=DNS:localhost,IP:127.0.0.1,IP:::1,IP:192.168.68.81"
```
The phone still shows a self-signed-certificate warning: accept it once. Windows Firewall must allow inbound TCP 5174. For links in
emails to open on the phone, start the backend with `APP_BASE_URL=https://192.168.68.81:5174/bp-monitor`.
