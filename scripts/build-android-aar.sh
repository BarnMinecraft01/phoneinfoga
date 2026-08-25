#!/usr/bin/env bash
#
# Compiles the Go package in mobile/ into an Android archive that the Gradle
# project in android/ links against.
#
# Requirements:
#   - Go (matching the version in go.mod)
#   - Android SDK           -> $ANDROID_HOME or $ANDROID_SDK_ROOT
#   - Android NDK (r25+)    -> $ANDROID_NDK_HOME, or $ANDROID_HOME/ndk/<version>
#
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUTPUT="${REPO_ROOT}/android/libs/phoneinfoga.aar"

# Keep the CLI and the bind runtime on the same revision: gomobile generates
# code against golang.org/x/mobile, and a mismatch produces confusing errors.
GOMOBILE_VERSION="$(
  cd "${REPO_ROOT}" && go list -m -f '{{.Version}}' golang.org/x/mobile
)"

# One .so per ABI. 386 is omitted: no shipping device needs it and it adds
# several MB to the archive.
TARGETS="android/arm64,android/arm,android/amd64"

# Matches minSdk in android/app/build.gradle.kts.
ANDROID_API=24

log() { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
die() { printf '\033[1;31merror:\033[0m %s\n' "$*" >&2; exit 1; }

command -v go >/dev/null 2>&1 || die "go is not on PATH"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "${SDK}" ] || die "set ANDROID_HOME (or ANDROID_SDK_ROOT) to your Android SDK"
[ -d "${SDK}" ] || die "Android SDK not found at ${SDK}"

# Locate the NDK: explicit env var first, then the newest one in the SDK.
NDK="${ANDROID_NDK_HOME:-}"
if [ -z "${NDK}" ] && [ -d "${SDK}/ndk" ]; then
  NDK="$(find "${SDK}/ndk" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -1)"
fi
[ -n "${NDK}" ] && [ -d "${NDK}" ] || die \
  "Android NDK not found; set ANDROID_NDK_HOME or install one under ${SDK}/ndk"

export ANDROID_HOME="${SDK}"
export ANDROID_NDK_HOME="${NDK}"

# Stamp the engine with the same version string the CLI reports.
VERSION="$(git -C "${REPO_ROOT}" describe --tags --always --dirty 2>/dev/null || echo dev)"

log "Go            $(go version | awk '{print $3}')"
log "SDK           ${ANDROID_HOME}"
log "NDK           ${ANDROID_NDK_HOME}"
log "gomobile      ${GOMOBILE_VERSION}"
log "version       ${VERSION}"

if ! command -v gomobile >/dev/null 2>&1; then
  log "Installing gomobile ${GOMOBILE_VERSION}"
  go install "golang.org/x/mobile/cmd/gomobile@${GOMOBILE_VERSION}"
  export PATH="$(go env GOPATH)/bin:${PATH}"
fi

log "Initialising gomobile"
gomobile init

mkdir -p "$(dirname "${OUTPUT}")"

log "Building ${OUTPUT}"
cd "${REPO_ROOT}"
gomobile bind \
  -target="${TARGETS}" \
  -androidapi "${ANDROID_API}" \
  -javapkg=com.phoneinfoga \
  -ldflags="-s -w -X github.com/sundowndev/phoneinfoga/v2/mobile.Version=${VERSION}" \
  -o "${OUTPUT}" \
  ./mobile

log "Done: ${OUTPUT} ($(du -h "${OUTPUT}" | cut -f1))"
