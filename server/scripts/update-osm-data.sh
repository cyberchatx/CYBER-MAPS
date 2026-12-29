#!/usr/bin/env bash
set -euo pipefail

# Automatisches Update-Skript für DACH- oder Europa-OSM-Daten (Cron z.B. sonntags 02:00 UTC)
# Beispiel-Crontab:
#   0 2 * * 0 /opt/cyber-maps-x/server/scripts/update-osm-data.sh dach >> /var/log/cybermaps-update.log 2>&1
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
elif [[ "$MODE" == "dach" ]]; then
  export VALHALLA_TILE_URLS="https://download.geofabrik.de/europe/germany-latest.osm.pbf https://download.geofabrik.de/europe/austria-latest.osm.pbf https://download.geofabrik.de/europe/switzerland-latest.osm.pbf"
  export PHOTON_COUNTRIES="de,at,ch"
  echo "[Cyber Maps X] Aktualisiere Valhalla & Photon für DACH (DE, AT, CH) ..."
else
  echo "Fehler: Unbekannter Modus '$MODE'. Erlaubt: dach | europe" >&2
  exit 1
fi

export VALHALLA_FORCE_REBUILD="True"
cd "$SERVER_DIR"

echo "[Cyber Maps X] Lade aktuelle Container-Images ..."
docker compose pull valhalla photon

echo "[Cyber Maps X] Starte Neuaufbau der Routing- und Suchindizes ..."
docker compose up -d --force-recreate valhalla photon

echo "[Cyber Maps X] Warte auf gesunde Dienste (Status: docker compose ps) ..."
for i in {1..30}; do
  if docker compose ps --format json | grep -q '"Health":"healthy"'; then
    break
  fi
  sleep 10
done

# Nach erfolgreichem Rebuild das Flag zurücksetzen, damit ein Neustart nicht erneut baut
export VALHALLA_FORCE_REBUILD="False"
echo "[Cyber Maps X] Update-Vorgang abgeschlossen."
