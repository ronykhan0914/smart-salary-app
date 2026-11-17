#!/usr/bin/env bash
set -euo pipefail

MANIFEST_URL="https://smart-salary-frontend-914.onrender.com/manifest.webmanifest"
mkdir -p android
TEMP_KEY_PASSWORD="$(openssl rand -hex 16)"

# Bubblewrap init is interactive. The answers below intentionally retain the
# current PWA host, start URL, Bengali app name, launcher icon, theme and
# portrait mode. Only the Android package ID is new and isolated.
# The generated release keystore is temporary in CI; the artifact is a
# separately debug-signed preview APK, not a Play Store/release build.
printf '%s\n' \
  '' \
  '' \
  '' \
  '' \
  'com.ronykhan.smartsalary' \
  '1' \
  '' \
  '' \
  '' \
  '' \
  '' \
  '' \
  '' \
  'n' \
  'n' \
  'android-preview.keystore' \
  'smart-salary-preview' \
  'y' \
  'Smart Salary Preview' \
  'Mobile App' \
  'Smart Salary' \
  'BD' \
  "$TEMP_KEY_PASSWORD" \
  "$TEMP_KEY_PASSWORD" \
  | script -q -e -c "bubblewrap init --manifest=$MANIFEST_URL --directory=android" /dev/null
