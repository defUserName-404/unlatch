#!/bin/sh
# Builds build/Unlatch.app. Installs nothing.
# SIGN_ID: a code signing identity, so macOS keeps permissions across rebuilds. Default: ad-hoc.
# SIGN_KEYCHAIN: the keychain file that holds it, if not the login keychain.
# VERSION: like 1.2.3. Without it, this is a development build, which never updates itself.
set -e
cd "$(dirname "$0")"
swift build -c release
app=build/Unlatch.app
rm -rf "$app" build/AppIcon.iconset
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
swift scripts/make-icon.swift build/AppIcon.iconset
iconutil -c icns -o "$app/Contents/Resources/AppIcon.icns" build/AppIcon.iconset
cp .build/release/Unlatch "$app/Contents/MacOS/"
cp Info.plist "$app/Contents/"
version=${VERSION:-0.0.0}
plutil -replace CFBundleShortVersionString -string "$version" "$app/Contents/Info.plist"
plutil -replace CFBundleVersion -string "${version%%-*}" "$app/Contents/Info.plist"
[ -z "${UPDATE_URL:-}" ] || plutil -replace UpdateURL -string "$UPDATE_URL" "$app/Contents/Info.plist"
codesign --force --sign "${SIGN_ID:--}" ${SIGN_KEYCHAIN:+--keychain "$SIGN_KEYCHAIN"} --options runtime "$app"
echo "Built $app"
