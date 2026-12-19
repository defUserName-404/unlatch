#!/bin/sh
# Builds build/Unlatch.app. Installs nothing.
# SIGN_ID: a code signing identity, so macOS keeps permissions across rebuilds. Default: ad-hoc.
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
codesign --force --sign "${SIGN_ID:--}" --options runtime "$app"
echo "Built $app"
