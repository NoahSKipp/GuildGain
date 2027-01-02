#!/usr/bin/env bash
# Usage: latest-json.sh <tag> <apk> <notes file>
set -euo pipefail
tag="$1" apk="$2"
page="https://github.com/$GITHUB_REPOSITORY/releases"
jq -n --arg tag "$tag" --arg apk "$(basename "$apk")" --arg page "$page" --rawfile body "$3" \
  --arg sha "$(sha256sum "$apk" | cut -d' ' -f1)" --argjson size "$(stat -c%s "$apk")" \
  --arg now "$(date -u +%Y-%m-%dT%H:%M:%SZ)" '{
    tag_name: $tag, name: "GuildGain \($tag)", body: $body,
    html_url: "\($page)/tag/\($tag)", published_at: $now,
    assets: [{
      name: $apk, size: $size, digest: "sha256:\($sha)", updated_at: $now,
      browser_download_url: "\($page)/download/\($tag)/\($apk)"
    }]
  }'
