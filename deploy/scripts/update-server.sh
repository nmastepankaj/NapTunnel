#!/usr/bin/env bash
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

echo "==> Pulling latest main from GitHub..."
docker run --rm -v "$REPO_DIR:/repo" -w /repo alpine/git -c safe.directory=/repo pull --ff-only origin main

echo "==> Rebuilding and restarting NapTunnel containers..."
cd "$REPO_DIR/deploy"
docker compose up -d --build
docker compose ps
