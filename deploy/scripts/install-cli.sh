#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
SOURCE_JAR="$REPO_ROOT/tunnel-cli/target/naptunnel-cli.jar"

if [ ! -f "$SOURCE_JAR" ]; then
    echo "Error: $SOURCE_JAR not found. Run 'mvn clean package' first." >&2
    exit 1
fi

mkdir -p "$HOME/.naptunnel" "$HOME/.local/bin"
cp "$SOURCE_JAR" "$HOME/.naptunnel/naptunnel-cli.jar"
cp "$SCRIPT_DIR/naptunnel" "$HOME/.local/bin/naptunnel"
chmod +x "$HOME/.local/bin/naptunnel"

echo "NapTunnel CLI installed to ~/.local/bin/naptunnel"
echo "Ensure ~/.local/bin is in your PATH, then run: naptunnel --help"
