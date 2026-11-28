#!/usr/bin/env bash
# Writes app/google-services.json for CI builds.
#   GOOGLE_SERVICES_JSON set   -> writes the real file from the secret (plain JSON or base64).
#   unset and REQUIRE_REAL=1   -> fails (release builds must use the real Firebase project).
#   unset otherwise            -> writes a placeholder so the Google Services plugin can run.
#                                 Enough to compile and run JVM unit tests; the app cannot talk to Firebase.
set -euo pipefail

OUT="app/google-services.json"

if [ -n "${GOOGLE_SERVICES_JSON:-}" ]; then
  if printf '%s' "$GOOGLE_SERVICES_JSON" | head -c 1 | grep -q '{'; then
    printf '%s' "$GOOGLE_SERVICES_JSON" > "$OUT"
  else
    printf '%s' "$GOOGLE_SERVICES_JSON" | base64 --decode > "$OUT"
  fi
  echo "Wrote $OUT from the GOOGLE_SERVICES_JSON secret."
  exit 0
fi

if [ "${REQUIRE_REAL:-0}" = "1" ]; then
  echo "::error::GOOGLE_SERVICES_JSON secret is not set. Add it under Settings > Secrets and variables > Actions." >&2
  exit 1
fi

cat > "$OUT" <<'JSON'
{
  "project_info": {
    "project_number": "000000000000",
    "project_id": "ci-placeholder",
    "storage_bucket": "ci-placeholder.appspot.com"
  },
  "client": [
    {
      "client_info": {
        "mobilesdk_app_id": "1:000000000000:android:0000000000000000",
        "android_client_info": { "package_name": "com.bitopibd.bglithelpdesk" }
      },
      "oauth_client": [],
      "api_key": [ { "current_key": "ci-placeholder" } ],
      "services": { "appinvite_service": { "other_platform_oauth_client": [] } }
    }
  ],
  "configuration_version": "1"
}
JSON
echo "GOOGLE_SERVICES_JSON not set; wrote a placeholder $OUT (build and unit tests only)."
