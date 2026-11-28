#!/usr/bin/env bash
# Security audit: secret scan + dependency vulnerabilities. Run before every release.
#   ./scripts/audit-security.sh            scans commits on this branch not yet in origin/main
#   BASE=<ref> ./scripts/audit-security.sh scans BASE..HEAD instead
# Needs: gitleaks (https://github.com/gitleaks/gitleaks/releases), Node.js 20.
set -euo pipefail

BASE="${BASE:-origin/main}"
fail=0

echo "== Secret scan (gitleaks) on ${BASE}..HEAD =="
if ! command -v gitleaks >/dev/null 2>&1; then
  echo "gitleaks not found. Install it, or rely on the CI 'security' job." >&2
  fail=1
elif ! gitleaks git --no-banner --redact --log-opts="${BASE}..HEAD" .; then
  fail=1
fi

echo "== Cloud Functions dependencies (npm audit, high and critical block) =="
if ! npm --prefix functions audit --omit=dev --audit-level=high; then
  fail=1
fi

if [ "$fail" -ne 0 ]; then
  echo "Security audit FAILED. Fix the findings before releasing." >&2
  exit 1
fi
echo "Security audit passed."
