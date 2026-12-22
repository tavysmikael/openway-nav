#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rmdir "$work" 2>/dev/null || find "$work" -depth -delete' EXIT
cp "$root/routing-data/centro-sp-roads.osm.pbf" "$work/roads.osm.pbf"

docker run --rm --network none -v "$work:/work" -w /work --entrypoint sh \
  ghcr.io/valhalla/valhalla:3.6.3 -ec '
    valhalla_build_config --mjolnir-tile-dir /work/tiles \
      --mjolnir-tile-extract /work/centro-sp.tar > valhalla.json
    valhalla_build_tiles -c valhalla.json roads.osm.pbf
    valhalla_build_extract -c valhalla.json
    gzip -nc centro-sp.tar > centro-sp.tar.gz
  '
cp "$work/centro-sp.tar.gz" "$root/app-offline/src/main/assets/centro-sp.tar.gzip"
