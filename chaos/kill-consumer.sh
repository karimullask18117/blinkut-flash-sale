#!/usr/bin/env bash
set -euo pipefail
echo "Killing notification-worker container mid-flow..."
docker compose stop notification-worker || true
sleep 5
echo "Restarting notification-worker to verify recovery & idempotent consumption..."
docker compose start notification-worker || true
