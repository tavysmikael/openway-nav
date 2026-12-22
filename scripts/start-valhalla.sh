#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 1 || ! -f "$1" ]]; then
  echo "Uso: $0 arquivo.osm.pbf" >&2
  exit 2
fi

pbf_dir=$(cd "$(dirname "$1")" && pwd)
pbf_name=$(basename "$1")
data_dir=$(mkdir -p "${OPENWAY_ROUTING_DATA:-routing-data}" && cd "${OPENWAY_ROUTING_DATA:-routing-data}" && pwd)
image=ghcr.io/valhalla/valhalla:3.6.3

exec docker run --rm -p "${OPENWAY_BIND:-127.0.0.1}:8002:8002" \
  --mount "type=bind,source=$pbf_dir,target=/input,readonly" \
  --mount "type=bind,source=$data_dir,target=/data" \
  --entrypoint sh "$image" -eu -c '
    valhalla_build_config --mjolnir-tile-dir /data/tiles > /data/config.json
    valhalla_build_tiles -c /data/config.json "/input/$1"
    exec valhalla_service /data/config.json 2
  ' openway "$pbf_name"
