#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
failed=0

check_hash() {
    local relative_path="$1"
    local expected="$2"
    local path="$ROOT/$relative_path"

    if [[ ! -f "$path" ]]; then
        echo "FAIL missing asset: $relative_path"
        failed=1
        return
    fi

    local actual
    actual="$(sha256sum "$path" | awk '{print toupper($1)}')"
    if [[ "$actual" != "$expected" ]]; then
        echo "FAIL hash mismatch: $relative_path ($actual)"
        failed=1
    else
        echo "PASS asset hash: $relative_path"
    fi
}

check_hash "app/src/main/res/drawable/ic_launcher_foreground.xml" \
    "BCA19F0BACDFFD9FC308F1B2AB63E480E0A80C574C4D21E2B9C14B0B46B27582"
check_hash "app/src/main/res/drawable/ic_launcher_monochrome.xml" \
    "E4038DD9FF5C0F564D85782948B44B9F7DE35215F14B63C14D5AF21F8DA6D33B"

mapfile -t files < <(
    find "$ROOT/app" "$ROOT/core" "$ROOT/.github" -type f \
        \( -name '*.kt' -o -name '*.kts' -o -name '*.xml' -o -name '*.toml' \
        -o -name '*.yml' -o -name '*.yaml' -o -name '*.properties' \
        -o -name '*.pro' -o -name '*.json' \) \
        -not -path '*/build/*' -not -path '*/.gradle/*' -not -path '*/.android-sdk/*' \
        -not -path '*/.tools/*' -not -path '*/captures/*' 2>/dev/null || true
)

while IFS= read -r -d '' file; do
    files+=("$file")
done < <(find "$ROOT" -maxdepth 1 -type f -name '*.gradle.kts' -print0)

if [[ ${#files[@]} -gt 0 ]]; then
    matches="$(grep -HniE 'auvalys' "${files[@]}" || true)"
    if [[ -n "$matches" ]]; then
        echo "$matches" | sed "s|^$ROOT/|FAIL |"
        failed=1
    else
        echo "PASS branding literals"
    fi
else
    echo "PASS branding literals (no files)"
fi

if [[ "$failed" -ne 0 ]]; then
    echo "Branding gate failed."
    exit 1
fi

echo "Branding gate passed."
