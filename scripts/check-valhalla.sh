#!/usr/bin/env bash
set -euo pipefail

endpoint=${1:-http://127.0.0.1:8002}
payload='{"locations":[{"lat":-23.55,"lon":-46.6398},{"lat":-23.548,"lon":-46.6362}],"costing":"auto","units":"kilometers","language":"pt-BR","shape_format":"polyline6"}'

curl --fail --silent --show-error --max-time 10 \
  -H 'Content-Type: application/json' --data "$payload" "$endpoint/route" |
  jq -e '.trip as $trip |
    $trip.status == 0 and
    ($trip.summary.length > 0.4 and $trip.summary.length < 0.8) and
    $trip.summary.time > 0 and
    ($trip.legs[0].shape | length > 8) and
    ($trip.legs[0].maneuvers | length >= 3)'
