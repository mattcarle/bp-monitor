#!/usr/bin/env bash
# Starts (or stops) the local dev identity provider from the sibling carle7-auth repo: Keycloak on http://localhost:8180
# (admin console admin/admin; test users such as bob@carle7.test / dev-password-1) and Mailpit on http://localhost:8025,
# which catches every email the IdP sends (verification, password reset).
#
# Usage: ./dev-idp.sh [start|stop|status|reset|logs]     (default: start)
#   reset  wipes the dev IdP's state (registered accounts) back to the realm file, then starts it again.
# CARLE7_AUTH_DIR overrides where the carle7-auth repo is (default: ../carle7-auth).
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
auth_dir="${CARLE7_AUTH_DIR:-$repo_root/../carle7-auth}"
[ -f "$auth_dir/docker-compose.dev.yml" ] || { echo "carle7-auth not found at $auth_dir (set CARLE7_AUTH_DIR)" >&2; exit 1; }
cd "$auth_dir"
compose() { docker compose -f docker-compose.dev.yml "$@"; }
ready_url="http://localhost:8180/realms/carle7"

docker info >/dev/null 2>&1 || { echo "Docker is not running - start Docker Desktop first." >&2; exit 1; }

start() {
  compose up -d
  printf 'Waiting for Keycloak'
  for _ in $(seq 1 60); do
    if curl -sf -o /dev/null "$ready_url"; then
      echo
      echo "Dev IdP is up:  Keycloak $ready_url   admin console http://localhost:8180/admin/ (admin/admin)"
      echo "                Mailpit  http://localhost:8025"
      return 0
    fi
    printf '.'; sleep 2
  done
  echo; echo "Keycloak did not become ready in 2 minutes - see: ./dev-idp.sh logs" >&2; exit 1
}

case "${1:-start}" in
  start)  start ;;
  stop)   compose stop ;;
  status) compose ps; curl -sf -o /dev/null "$ready_url" && echo "Keycloak: ready" || echo "Keycloak: not responding" ;;
  reset)  compose down; start ;;
  logs)   compose logs -f --tail=100 ;;
  *) echo "Usage: $0 [start|stop|status|reset|logs]" >&2; exit 2 ;;
esac
