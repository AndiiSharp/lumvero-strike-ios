#!/bin/bash
# Archive and upload when App Store Connect secrets are present. Never print secret values.
set -euo pipefail

if [ -z "${ASC_KEY_ID:-}" ] || [ -z "${ASC_ISSUER_ID:-}" ] || [ -z "${ASC_KEY_P8:-}" ]; then
  echo "App Store upload skipped"
  exit 0
fi
if [ -z "${TEAM_ID:-}" ] || [ -z "${DIST_P12_B64:-}" ] || [ -z "${DIST_P12_PASS:-}" ]; then
  echo "App Store upload skipped"
  exit 0
fi
if [ -z "${PROFILE_B64:-}" ] || [ -z "${PROFILE_UUID:-}" ]; then
  echo "App Store upload skipped"
  exit 0
fi

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="${RUNNER_TEMP:-/tmp}/lumvero-upload"
export WORK
mkdir -p "$WORK"
chmod 700 "$WORK"
KEYCHAIN="$WORK/build.keychain-db"
KC_PASS="$(openssl rand -hex 24)"

python3 - <<'PY'
import base64, os, pathlib
work = pathlib.Path(os.environ["WORK"])
work.joinpath("dist.p12").write_bytes(base64.b64decode(os.environ["DIST_P12_B64"]))
work.joinpath("profile.mobileprovision").write_bytes(base64.b64decode(os.environ["PROFILE_B64"]))
key = work.joinpath("AuthKey.p8")
text = os.environ["ASC_KEY_P8"]
if not text.endswith("\n"):
    text += "\n"
key.write_text(text)
os.chmod(key, 0o600)
PY

security create-keychain -p "$KC_PASS" "$KEYCHAIN"
security default-keychain -s "$KEYCHAIN"
security unlock-keychain -p "$KC_PASS" "$KEYCHAIN"
security set-keychain-settings -lut 3600 "$KEYCHAIN"
security import "$WORK/dist.p12" -k "$KEYCHAIN" -P "$DIST_P12_PASS" -T /usr/bin/codesign -T /usr/bin/security >/dev/null
security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k "$KC_PASS" "$KEYCHAIN" >/dev/null

PROFILE_DIR="$HOME/Library/MobileDevice/Provisioning Profiles"
mkdir -p "$PROFILE_DIR"
cp "$WORK/profile.mobileprovision" "$PROFILE_DIR/${PROFILE_UUID}.mobileprovision"
security cms -D -i "$WORK/profile.mobileprovision" > "$WORK/profile.plist"
PROFILE_NAME="$(/usr/libexec/PlistBuddy -c 'Print :Name' "$WORK/profile.plist")"
IDENTITY="$(security find-identity -v -p codesigning "$KEYCHAIN" | sed -n 's/.*"\(.*Distribution.*\)".*/\1/p' | head -1)"
if [ -z "$IDENTITY" ]; then
  echo "No distribution certificate in the imported keychain"
  exit 1
fi
echo "Distribution identity found. Profile name length ${#PROFILE_NAME}."

cat > "$WORK/ExportOptions.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key>
  <string>app-store-connect</string>
  <key>teamID</key>
  <string>${TEAM_ID}</string>
  <key>signingStyle</key>
  <string>manual</string>
  <key>uploadSymbols</key>
  <true/>
  <key>provisioningProfiles</key>
  <dict>
    <key>digital.lumvero.strike</key>
    <string>${PROFILE_NAME}</string>
  </dict>
</dict>
</plist>
EOF

cd "$ROOT/strike"
xcodegen generate
xcodebuild \
  -project LumveroStrike.xcodeproj \
  -scheme LumveroStrike \
  -configuration Release \
  -destination 'generic/platform=iOS' \
  -archivePath "$WORK/LumveroStrike.xcarchive" \
  archive \
  CODE_SIGNING_ALLOWED=YES \
  CODE_SIGNING_REQUIRED=YES \
  CODE_SIGN_STYLE=Manual \
  DEVELOPMENT_TEAM="$TEAM_ID" \
  CODE_SIGN_IDENTITY="$IDENTITY" \
  PROVISIONING_PROFILE_SPECIFIER="$PROFILE_NAME" \
  CURRENT_PROJECT_VERSION="${BUILD_NR:-1}" \
  MARKETING_VERSION=1.0

xcodebuild -exportArchive \
  -archivePath "$WORK/LumveroStrike.xcarchive" \
  -exportPath "$WORK/export" \
  -exportOptionsPlist "$WORK/ExportOptions.plist"

IPA="$(find "$WORK/export" -name '*.ipa' | head -1)"
if [ -z "$IPA" ]; then
  echo "IPA missing"
  exit 1
fi
mkdir -p "$HOME/private_keys"
cp "$WORK/AuthKey.p8" "$HOME/private_keys/AuthKey_${ASC_KEY_ID}.p8"
chmod 600 "$HOME/private_keys/AuthKey_${ASC_KEY_ID}.p8"
xcrun altool --upload-app -f "$IPA" -t ios --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID"
echo "Upload submitted"
rm -rf "$WORK"
security delete-keychain "$KEYCHAIN" || true
