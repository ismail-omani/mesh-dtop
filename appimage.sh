#!/usr/bin/env bash
# Сборка AppImage Linux-клиента: ./appimage.sh
#
# Делает дистрибутив с bundled JRE (:linux:createDistributable), раскладывает
# AppDir и упаковывает его appimagetool'ом. Результат:
#   dist/mesh-dtop-<version>-x86_64.AppImage
#
# appimagetool скачивается один раз в dist/tools/ (можно переопределить
# переменной APPIMAGETOOL). FUSE не нужен: используется --appimage-extract-and-run.
set -euo pipefail

DIR="$(cd -- "$(dirname -- "$(readlink -f -- "${BASH_SOURCE[0]}")")" && pwd)"
VERSION="$(grep -oP 'packageVersion\s*=\s*"\K[^"]+' "$DIR/linux/build.gradle.kts")"
VERSION="${VERSION:-2.6.0}"

if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Android/Sdk" ]; then
    export ANDROID_HOME="$HOME/Android/Sdk"
fi
if [ -n "${ANDROID_HOME:-}" ]; then
    export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
fi

TOOLS="$DIR/dist/tools"
APPIMAGETOOL="${APPIMAGETOOL:-$TOOLS/appimagetool-x86_64.AppImage}"
APPDIR="$DIR/dist/appdir/mesh-dtop.AppDir"
OUT="$DIR/dist/mesh-dtop-$VERSION-x86_64.AppImage"
SRC="$DIR/linux/build/compose/binaries/main/app/mesh-dtop"

echo "==> Дистрибутив с JRE"
"$DIR/gradlew" -p "$DIR" :linux:createDistributable --console=plain

echo "==> AppDir"
rm -rf "$DIR/dist/appdir"
mkdir -p "$APPDIR" "$TOOLS"
cp -a "$SRC/bin" "$SRC/lib" "$APPDIR/"
cp "$DIR/linux/src/main/resources/icon.png" "$APPDIR/mesh-dtop.png"
ln -sf mesh-dtop.png "$APPDIR/.DirIcon"

cat > "$APPDIR/AppRun" <<'EOF'
#!/bin/sh
APPDIR="$(dirname "$(readlink -f "$0")")"
# AppImage монтируется read-only, поэтому данные — в пользовательском каталоге.
export MESH_DTOP_HOME="${MESH_DTOP_HOME:-${XDG_DATA_HOME:-$HOME/.local/share}/mesh-dtop}"
mkdir -p "$MESH_DTOP_HOME"
exec "$APPDIR/bin/mesh-dtop" "$@"
EOF
chmod +x "$APPDIR/AppRun"

cat > "$APPDIR/mesh-dtop.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=mesh-dtop
Comment=Свободный клиент МЭШ для Linux
Exec=mesh-dtop
Icon=mesh-dtop
Categories=Education;
Terminal=false
EOF

if [ ! -x "$APPIMAGETOOL" ]; then
    echo "==> Скачиваю appimagetool"
    curl -L --fail --max-time 300 -o "$APPIMAGETOOL" \
        https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage
    chmod +x "$APPIMAGETOOL"
fi

echo "==> Упаковка"
APPIMAGE_EXTRACT_AND_RUN=1 "$APPIMAGETOOL" "$APPDIR" "$OUT"
ls -lh "$OUT"
