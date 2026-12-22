#!/bin/sh
# install.sh            Installs or updates Unlatch for the current user. Needs no root.
# install.sh --remove   Removes it, including the linked phone.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
app=$HOME/.local/share/unlatch
data=${XDG_DATA_HOME:-$HOME/.local/share}
id=com.defusername.unlatch
icons=$data/icons/hicolor
icon=$icons/256x256/apps/$id.png
menu=$data/applications/$id.desktop
units=${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user
config=${XDG_CONFIG_HOME:-$HOME/.config}/unlatch

fail() { echo "unlatch: $1" >&2; exit 1; }
# Desktops keep a list of icons, and read the folder again only when it is newer than that list.
refresh_icons() { [ ! -d "$icons" ] || touch "$icons"; }
[ "$(id -u)" -ne 0 ] || fail "run this as yourself, not as root"
command -v systemctl >/dev/null || fail "this needs a Linux with systemd"

if [ "${1:-}" = --remove ]; then
    systemctl --user disable --now unlatch.service 2>/dev/null || true
    rm -f "$units/unlatch.service" "$menu" "$icon" "$config/link-code" "$config/phone.json"
    rm -rf "$app"
    refresh_icons
    systemctl --user daemon-reload
    echo "Unlatch is removed."
    exit 0
fi
[ $# -eq 0 ] || fail "unknown option $1"

/usr/bin/python3 -c 'import sys; sys.exit(sys.version_info < (3, 9))' 2>/dev/null ||
    fail "this needs Python 3.9 or later at /usr/bin/python3"
/usr/bin/python3 -c 'import gi; gi.require_version("Gtk", "4.0"); from gi.repository import Gtk' 2>/dev/null ||
    fail "GTK 4 for Python is missing. Install python3-gi and gir1.2-gtk-4.0 (Debian, Ubuntu), python3-gobject and gtk4 (Fedora), or python-gobject and gtk4 (Arch)"
systemctl cat bluetooth.service >/dev/null 2>&1 || fail "BlueZ is missing. Install the bluez package"

picture=$here/icon.png
[ -f "$picture" ] || picture=$here/../docs/icon.png # In a clone.

mkdir -p "$app" "$units" "$(dirname "$icon")" "$(dirname "$menu")"
rm -f "$app/VERSION" # Not in a development build.
cp "$here/unlatch.py" "$here/unlatch_core.py" "$here/unlatch_p256.py" "$here/unlatch_window.py" "$app/"
[ ! -f "$here/VERSION" ] || cp "$here/VERSION" "$app/"
chmod 755 "$app/unlatch.py"
cp "$picture" "$icon"
refresh_icons # Before the menu entry, which makes the desktop look for the icon.
sed "s|@APP@|$app|" "$here/$id.desktop" >"$menu"
cp "$here/unlatch.service" "$units/"
systemctl --user daemon-reload
systemctl --user enable unlatch.service
systemctl --user restart unlatch.service

echo "Unlatch is running, and starts by itself when you log in."
echo "Its window links your phone. Open it from your apps, under Unlatch."
if [ -n "${WAYLAND_DISPLAY:-}${DISPLAY:-}" ]; then
    setsid "$app/unlatch.py" >/dev/null 2>&1 &
fi
