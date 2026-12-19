#!/usr/bin/env bash
# Runs the Vite dev server on port 5175 (proxying /bp-monitor/api to the backend from ./dev-backend.sh).
# Open https://localhost:5175/bp-monitor/ (http:// if there is no certificate in certs/).
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$repo_root/frontend"

if (echo >/dev/tcp/127.0.0.1/5175) 2>/dev/null; then
  echo "Port 5175 is already in use (frontend already running?). The IdP only allows 5175, so stop it first." >&2
  exit 1
fi
[ -d node_modules ] || npm install

if [ -f ../certs/dev-cert.pem ] || [ -f ../certs/localhost-cert.pem ]; then
  scheme=https
else
  scheme=http
  export BACKEND_URL="${BACKEND_URL:-http://localhost:8082}"
fi
echo "Frontend: $scheme://localhost:5175/bp-monitor/"
exec npm run dev
