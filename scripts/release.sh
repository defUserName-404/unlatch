#!/bin/sh
# release.sh build v1.2.3     Builds, tests and signs all apps from that tag, into build/release/.
# release.sh publish v1.2.3   Waits for the tag to reach GitHub, then uploads them as a release.
# Normally run by .githooks/pre-push. Keys: ~/.unlatch-release, see docs/releasing.md.
set -eu
unset $(git rev-parse --local-env-vars) # Set inside a hook; they would confuse the checkout below.
root=$(cd "$(dirname "$0")/.." && pwd)
command=$1 tag=$2
keys=$HOME/.unlatch-release

fail() { echo "release: $1" >&2; exit 1; }
echo "$tag" | grep -Eq '^v[0-9]+\.[0-9]{1,2}\.[0-9]{1,2}(-[a-z0-9.]+)?$' || fail "'$tag' is not like v1.2.3"
version=${tag#v}
out=$root/build/release/$tag

build() {
    [ -f "$keys/env" ] && [ -f "$keys/linux.pem" ] || fail "no signing keys in $keys"
    set -a; . "$keys/env"; set +a
    gh release view "$tag" >/dev/null 2>&1 && fail "$tag is already released. Use a new version"
    src=$(mktemp -d)
    trap 'git -C "$root" worktree remove --force "$src" 2>/dev/null || rm -rf "$src"' EXIT
    git -C "$root" worktree add -q --detach "$src" "refs/tags/$tag" # Exactly the tag, nothing uncommitted.
    rm -rf "$out"; mkdir -p "$out"

    UNLATCH_KEY_PASSWORD=$(security find-generic-password -s unlatch-release -a signing -w) || fail "no key password"
    export UNLATCH_KEY_PASSWORD UNLATCH_KEYSTORE="$keys/android.jks" VERSION="$version"

    echo "release: building $tag for Android"
    (cd "$src/android" && ./gradlew -q :app:testReleaseUnitTest :app:assembleRelease)
    cp "$src/android/app/build/outputs/apk/release/app-release.apk" "$out/Unlatch.apk"

    echo "release: building $tag for Mac"
    security unlock-keychain -p "$UNLATCH_KEY_PASSWORD" "$keys/mac.keychain-db"
    SIGN_KEYCHAIN=$keys/mac.keychain-db
    SIGN_ID=$(openssl x509 -in "$keys/mac.crt" -noout -fingerprint -sha1 | sed 's/.*=//; s/://g')
    export SIGN_ID SIGN_KEYCHAIN
    (cd "$src/mac" && swift test -q >"$out/mac-test.log" 2>&1) || fail "Mac tests failed, see $out/mac-test.log"
    "$src/mac/build.sh" >"$out/mac-build.log" 2>&1 || fail "Mac build failed, see $out/mac-build.log"
    ditto -c -k --keepParent "$src/mac/build/Unlatch.app" "$out/Unlatch-mac.zip"

    echo "release: building $tag for Linux"
    /usr/bin/python3 -B -m unittest discover -s "$src/linux/tests" >"$out/linux-test.log" 2>&1 || fail "Linux tests failed, see $out/linux-test.log"
    linux=$src/build/unlatch-linux
    mkdir -p "$linux"
    cp "$src/linux/unlatch.py" "$src/linux/unlatch_core.py" "$src/linux/unlatch_p256.py" "$src/linux/unlatch_update.py" \
        "$src/linux/unlatch_window.py" \
        "$src/linux/unlatch.service" "$src/linux/com.defusername.unlatch.desktop" "$src/linux/install.sh" "$linux/"
    cp "$src/docs/icon.png" "$linux/icon.png"
    echo "$version" >"$linux/VERSION"
    COPYFILE_DISABLE=1 tar -czf "$out/Unlatch-linux.tar.gz" --uid 0 --gid 0 -C "$src/build" unlatch-linux
    signature=$out/Unlatch-linux.tar.gz.sig
    openssl dgst -sha256 -sign "$keys/linux.pem" -passin env:UNLATCH_KEY_PASSWORD -out "$signature" "$out/Unlatch-linux.tar.gz"
    # Checked with the key that the app has. A release signed with another would never be installed.
    /usr/bin/python3 -B -c 'import sys; sys.path.insert(0, sys.argv[1]); import unlatch_update as u
sys.exit(not u.signed(open(sys.argv[2], "rb").read(), open(sys.argv[3], "rb").read()))' \
        "$src/linux" "$out/Unlatch-linux.tar.gz" "$signature" || fail "the Linux signature does not match the key in unlatch_update.py"

    echo "$version" >"$out/version.txt" # What the apps read to find out about a new version.
    echo "release: $tag is built"
}

publish() {
    tries=0
    until git -C "$root" ls-remote --exit-code origin "refs/tags/$tag" >/dev/null 2>&1; do
        tries=$((tries + 1)); [ $tries -lt 60 ] || fail "$tag never reached GitHub"
        sleep 2
    done
    case $tag in *-*) pre=--prerelease ;; *) pre=--latest ;; esac
    cd "$root"
    gh release create "$tag" "$out/Unlatch.apk" "$out/Unlatch-mac.zip" "$out/Unlatch-linux.tar.gz" "$out/Unlatch-linux.tar.gz.sig" "$out/version.txt" \
        --verify-tag --title "Unlatch $version" --generate-notes $pre
    osascript -e "display notification \"$tag is on GitHub\" with title \"Unlatch released\"" >/dev/null 2>&1 || true
}

case $command in build) build ;; publish) publish ;; *) fail "unknown command $command" ;; esac
