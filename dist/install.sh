#!/usr/bin/env bash
# Sluice installer
# Apache-2.0
set -euo pipefail

INSTALL_DIR="${1:-/opt/sluice}"
BIN_LINK="/usr/local/bin/sluice"
DESKTOP_DIR="${HOME}/.local/share/applications"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(dirname "$SCRIPT_DIR")"

echo "=== Sluice Installer ==="
echo "Install directory: $INSTALL_DIR"
echo ""

# Check Java
if ! command -v java &>/dev/null; then
    echo "Warning: Java not found in PATH. Install Java 21+ before running Sluice."
fi

# Build if needed
if [ ! -d "$PROJECT_ROOT/sluice-app/target" ]; then
    echo "Building Sluice..."
    (cd "$PROJECT_ROOT" && mvn -q -DskipTests package)
fi

echo "Installing to $INSTALL_DIR..."
sudo mkdir -p "$INSTALL_DIR/lib"

# Copy all module jars and their dependencies
for mod in sluice-core sluice-proxy sluice-api sluice-app; do
    if [ -d "$PROJECT_ROOT/$mod/target" ]; then
        for jar in "$PROJECT_ROOT/$mod/target"/*.jar; do
            [ -f "$jar" ] || continue
            sudo cp "$jar" "$INSTALL_DIR/lib/"
        done
    fi
done

# Copy dependency jars (from sluice-app which pulls everything transitively)
if [ -d "$PROJECT_ROOT/sluice-app/target/dependency" ]; then
    sudo cp "$PROJECT_ROOT/sluice-app/target/dependency"/*.jar "$INSTALL_DIR/lib/" 2>/dev/null || true
fi

# Install launcher script
sudo cp "$SCRIPT_DIR/sluice" "$INSTALL_DIR/sluice"
sudo chmod +x "$INSTALL_DIR/sluice"

# Create /usr/local/bin symlink
sudo ln -sf "$INSTALL_DIR/sluice" "$BIN_LINK"
echo "Launcher: $BIN_LINK -> $INSTALL_DIR/sluice"

# Install .desktop entry
mkdir -p "$DESKTOP_DIR"
sed "s|Exec=sluice|Exec=$BIN_LINK|" "$SCRIPT_DIR/sluice.desktop" > "$DESKTOP_DIR/sluice.desktop"
echo "Desktop entry: $DESKTOP_DIR/sluice.desktop"

echo ""
echo "=== Installation complete ==="
echo ""
echo "First-run setup:"
echo "  1. Start Sluice:  sluice"
echo "  2. Export the CA certificate:"
echo "     The CA is stored at ~/.sluice/ca/sluice-ca.p12"
echo "     To export PEM for browsers:"
echo "       keytool -exportcert -keystore ~/.sluice/ca/sluice-ca.p12 -storepass sluice \\"
echo "         -alias sluice-ca -rfc > sluice-ca.crt"
echo "  3. Import sluice-ca.crt into your browser's certificate store:"
echo "     Firefox: Settings > Privacy & Security > View Certificates > Import"
echo "     Chrome:  Settings > Privacy and security > Security > Manage certificates > Import"
echo "     System:  sudo cp sluice-ca.crt /usr/local/share/ca-certificates/ && sudo update-ca-certificates"
echo "  4. Configure your browser to use proxy 127.0.0.1:8080"
echo ""
