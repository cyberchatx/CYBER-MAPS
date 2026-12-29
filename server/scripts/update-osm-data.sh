#!/usr/bin/env bash
set -euo pipefail

# Automatisches Update-Skript für DACH- oder Europa-OSM-Daten (Cron z.B. sonntags 02:00 UTC)
# Aufruf:
#   ./update-osm-data.sh dach
#   ./update-osm-data.sh europe

MODE="${1:-dach}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVER_DIR="$(dirname "$SCRIPT_DIR")"

if [[ "$MODE" == "europe" ]]; then
  export VALHALLA_TILE_URLS="https://download.geofabrik.de/europe-latest.osm.pbf"
  export PHOTON_COUNTRIES=""
  echo "[Cyber Maps X] Aktualisiere Valhalla & Photon für EUROPA ..."
else
  export VALHALLA_TILE_URLS="https://download.geofabrik.de/europe/germany-latest.osm.pbf https://download.geofabrik.de/europe/austria-latest.osm.pbf https://download.geofabrik.de/europe/switzerland-latest.osm.pbf"
  export PHOTON_COUNTRIES="de,at,ch"
  echo "[Cyber Maps X] Aktualisiere Valhalla & Photon für DACH (DE, AT, CH) ..."
fi

export VALHALLA_FORCE_REBUILD="True"
cd "$SERVER_DIR"
docker compose pull valhalla photon
docker compose up -d --force-recreate valhalla photon
echo "[Cyber Maps X] Daten-Update gestartet. Health-Status prüfen mit: docker compose ps"
