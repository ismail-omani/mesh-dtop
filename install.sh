#!/usr/bin/env bash
# Установщик mesh-dtop: скачивает свежий AppImage и регистрирует приложение.
#
#   curl -fsSL https://raw.githubusercontent.com/ismail-omani/mesh-dtop/main/install.sh | bash
#   ./install.sh
#
# Делает:
#   1. Скачивает последний AppImage в ~/.local/opt/mesh-dtop/mesh-dtop.AppImage
#   2. Создаёт ярлык в списке приложений (~/.local/share/applications)
#   3. Создаёт ярлык на рабочем столе (~/Desktop, если есть)
#
# GUI не обязателен: если есть zenity, показываются окна прогресса и завершения.
set -euo pipefail

APP="mesh-dtop"
REPO="ismail-omani/mesh-dtop"
DEST_DIR="${XDG_DATA_HOME:-$HOME/.local}/opt/$APP"
DEST="$DEST_DIR/$APP.AppImage"
APPS_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
DESKTOP_DIR="$HOME/Desktop"

log()  { printf '\033[1;36m[mesh-dtop]\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m[ OK ]\033[0m %s\n' "$*"; }
fail() { printf '\033[1;31m[ОШИБКА]\033[0m %s\n' "$*" >&2; exit 1; }

gui() {
    # zenity — необязательная надстройка: без неё просто работает терминал.
    if command -v zenity >/dev/null 2>&1 && [ -n "${DISPLAY:-}" ]; then
        zenity --info --title="mesh-dtop" --text="$1" --width=420 2>/dev/null || true
    fi
}

log "Установщик mesh-dtop"
log "Каталог установки: $DEST_DIR"

command -v curl >/dev/null 2>&1 || fail "нужен curl"
command -v python3 >/dev/null 2>&1 || fail "нужен python3"

# 1. Адрес последнего AppImage из стабильного релиза канала main.
log "Запрашиваю последний релиз $REPO…"
URL="$(curl -fsSL "https://api.github.com/repos/$REPO/releases/latest" | python3 -c '
import json, sys
data = json.load(sys.stdin)
version = data.get("tag_name", "").lstrip("v")
assets = [a for a in data.get("assets", []) if a.get("name", "").endswith(".AppImage")]
# Сначала AppImage версии самого релиза, иначе — самый свежий по дате.
exact = [a for a in assets if version and version in a["name"]]
chosen = exact[0] if exact else sorted(assets, key=lambda a: a.get("updated_at", ""))[-1]
print(chosen["browser_download_url"])
')"
[ -n "$URL" ] || fail "не удалось найти AppImage в последнем релизе"
log "Скачиваю: $URL"

mkdir -p "$DEST_DIR"
curl -fL --progress-bar -o "$DEST.tmp" "$URL"
mv "$DEST.tmp" "$DEST"
chmod +x "$DEST"
ok "AppImage установлен: $DEST"

# 2. Иконка: достаём из AppImage, если получается распаковать без FUSE.
ICON="$DEST_DIR/icon.png"
if [ ! -f "$ICON" ]; then
    TMP="$(mktemp -d)"
    if "$DEST" --appimage-extract >/dev/null 2>&1; then
        if [ -f "$TMP/squashfs-root/mesh-dtop.png" ]; then
            cp "$TMP/squashfs-root/mesh-dtop.png" "$ICON"
        fi
    fi
    rm -rf "$TMP" squashfs-root 2>/dev/null || true
fi

# 3. Ярлык в списке приложений.
mkdir -p "$APPS_DIR"
cat > "$APPS_DIR/$APP.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=mesh-dtop
Comment=Свободный клиент МЭШ для Linux
Exec=$DEST
Icon=$ICON
Categories=Education;
Terminal=false
EOF
ok "Ярлык в списке приложений: $APPS_DIR/$APP.desktop"

# 4. Ярлык на рабочем столе (не во всех средах каталог существует).
if [ -d "$DESKTOP_DIR" ]; then
    cp "$APPS_DIR/$APP.desktop" "$DESKTOP_DIR/$APP.desktop"
    chmod +x "$DESKTOP_DIR/$APP.desktop"
    ok "Ярлык на рабочем столе: $DESKTOP_DIR/$APP.desktop"
fi

ok "Установка завершена. Запуск: $DEST"
gui "mesh-dtop установлен!\n\nЯрлык появился в списке приложений.\nЗапуск: $DEST"
