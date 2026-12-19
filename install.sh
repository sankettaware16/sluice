#!/usr/bin/env bash
# Sluice Installer — Linux / macOS
set -e

echo "╔══════════════════════════════════════════╗"
echo "║   Sluice — Security Testing Suite        ║"
echo "║   Installer v0.1.0                       ║"
echo "╚══════════════════════════════════════════╝"
echo

# Check Java
if ! command -v java &>/dev/null; then
    echo "❌ Java 21+ is required. Install it first:"
    echo "   Ubuntu/Debian: sudo apt install openjdk-21-jdk"
    echo "   Fedora:        sudo dnf install java-21-openjdk"
    echo "   macOS:         brew install openjdk@21"
    echo "   Arch:          sudo pacman -S jdk21-openjdk"
    exit 1
fi

JAVA_VER=$(java -version 2>&1 | head -1 | sed 's/.*"\([0-9]*\).*/\1/')
if [ "$JAVA_VER" -lt 21 ] 2>/dev/null; then
    echo "❌ Java 21+ required (found Java $JAVA_VER)."
    exit 1
fi
echo "✅ Java $JAVA_VER detected"

# Check Maven
MVN=""
if command -v mvn &>/dev/null; then
    MVN="mvn"
elif [ -x "$HOME/opt/maven/bin/mvn" ]; then
    MVN="$HOME/opt/maven/bin/mvn"
else
    echo "❌ Maven 3.9+ is required. Install it first:"
    echo "   Ubuntu/Debian: sudo apt install maven"
    echo "   macOS:         brew install maven"
    exit 1
fi
echo "✅ Maven detected"

# Build
echo
echo "🔨 Building Sluice..."
$MVN package -DskipTests -q
$MVN dependency:copy-dependencies -pl sluice-app -q
echo "✅ Build complete"

# Install launcher
INSTALL_DIR="${INSTALL_DIR:-$HOME/.local/bin}"
mkdir -p "$INSTALL_DIR"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cat > "$INSTALL_DIR/sluice" << LAUNCHER
#!/usr/bin/env bash
exec java -Xmx2g --add-opens java.desktop/javax.swing=ALL-UNNAMED \\
    -cp "$SCRIPT_DIR/sluice-app/target/sluice-app-0.1.0-SNAPSHOT.jar:$SCRIPT_DIR/sluice-app/target/dependency/*" \\
    dev.sluice.app.Sluice "\$@"
LAUNCHER
chmod +x "$INSTALL_DIR/sluice"
echo "✅ Launcher installed: $INSTALL_DIR/sluice"

# Linux desktop entry
if [ "$(uname)" = "Linux" ]; then
    DESKTOP_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
    ICON_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/icons/hicolor/256x256/apps"
    mkdir -p "$DESKTOP_DIR" "$ICON_DIR"

    # Copy icon
    if [ -f "$SCRIPT_DIR/sluice-app/src/main/resources/dev/sluice/app/sluice-icon.png" ]; then
        cp "$SCRIPT_DIR/sluice-app/src/main/resources/dev/sluice/app/sluice-icon.png" "$ICON_DIR/sluice.png"
    fi

    cat > "$DESKTOP_DIR/sluice.desktop" << DESKTOP
[Desktop Entry]
Type=Application
Name=Sluice
Comment=Open Source Security Testing Suite
Exec=$INSTALL_DIR/sluice
Icon=sluice
Categories=Development;Security;Network;
Terminal=false
StartupWMClass=dev-sluice-app-Sluice
Keywords=proxy;security;pentest;web;interceptor;scanner;
DESKTOP
    echo "✅ Desktop entry created — Sluice is in your application menu"
fi

echo
echo "🚀 Installation complete! Run 'sluice' to start."
echo "   Or find Sluice in your application menu."
