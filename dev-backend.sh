#!/usr/bin/env bash
# Runs the backend for local development on port 8082, logging in through the dev IdP (./dev-idp.sh).
# The OIDC settings need no configuration: the defaults point at the dev IdP and its `bp-monitor` client.
# Reminder links are also written to the log (MAIL_LOG_LINKS=true), so no mail server is needed.
#
# HTTPS (using the certificate in certs/) matches the frontend dev server; with no certificate it falls back to plain http.
# Anything you set in the environment wins, e.g. APP_BASE_URL=https://192.168.1.20:5175/bp-monitor to use it from a phone.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$repo_root"
port="${SERVER_PORT:-8082}"

if (echo >"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then
  echo "Port $port is already in use (an older backend still running?). Stop it, then run this again." >&2
  exit 1
fi
curl -sf -o /dev/null http://localhost:8180/realms/carle7 \
  || echo "Warning: the dev IdP is not answering on :8180 - run ./dev-idp.sh first (logging in will fail until it is up)." >&2

export MSYS2_ENV_CONV_EXCL="APP_BASE_PATH"   # Git Bash must not turn APP_BASE_PATH=/bp-monitor into a Windows file path (not MSYS_NO_PATHCONV: mvnw needs path conversion for its classpath)
export APP_BASE_PATH="${APP_BASE_PATH:-/bp-monitor}"
export MAIL_LOG_LINKS="${MAIL_LOG_LINKS:-true}"
export SWAGGER="${SWAGGER:-true}"              # Swagger UI / API docs (never enabled in Docker)
export H2_CONSOLE="${H2_CONSOLE:-true}"        # database console, local only (never enabled in Docker)
if [ -f certs/dev-cert.pem ] || [ -f certs/localhost-cert.pem ]; then
  scheme=https
else
  scheme=http
  export SSL_ENABLED="${SSL_ENABLED:-false}" COOKIE_SECURE="${COOKIE_SECURE:-false}"
fi
export APP_BASE_URL="${APP_BASE_URL:-$scheme://localhost:5175/bp-monitor}"

echo "Backend on $scheme://localhost:$port  (app URL $APP_BASE_URL)"
if [ "$SWAGGER" = "true" ]; then
  echo "Swagger UI:  $scheme://localhost:5175/bp-monitor/swagger-ui.html  (via Vite, so it shares your login; backend direct: $scheme://localhost:$port/swagger-ui.html)"
fi
if [ "$H2_CONSOLE" = "true" ]; then
  echo "H2 console:  $scheme://localhost:$port/h2-console   JDBC URL jdbc:h2:file:./data/bpmonitor, user sa, no password"
fi
exec ./mvnw spring-boot:run
