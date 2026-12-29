# Cyber Maps X™ – Server-Stack (DACH)

Produktionsreife Docker-Compose-Konfiguration für eigene Navigations-Server:

- **Valhalla** (`ghcr.io/gis-ops/docker-valhalla`) – Lkw- und Pkw-Routing (`DE`, `AT`, `CH`, erweiterbar auf Europa)
- **Photon** (`rtuszik/photon-docker`) – Ortssuche / Geocoding für `de,at,ch`
- **Nginx Reverse Proxy** – TLS 1.2/1.3, HTTP/2, HSTS, Rate- & Verbindungs-Limits (`429`), **keine Zugriffs-/Standort-Logs (`access_log off`)**
- **Certbot** (optionales Profil `letsencrypt`) – automatische Zertifikatserneuerung per ACME Webroot
- **Monitoring** – Prometheus, Blackbox Exporter, Nginx Exporter, Node Exporter, Alert-Regeln & Grafana (Telemetrie deaktiviert, nur lokal auf `127.0.0.1` gebunden)

## Schnellstart

```bash
cd server
cp .env.example .env
# Passwort in .env für GRAFANA_ADMIN_PASSWORD setzen!

# Lokales Test-Zertifikat erzeugen:
./scripts/generate-dev-certs.sh nav.localhost

# Stack starten:
docker compose up -d
```

Für Let's Encrypt in Produktion:

```bash
docker compose --profile letsencrypt up -d
```

## Endpunkte

- `https://<domain>/health` – Proxy-Healthcheck
- `https://<domain>/valhalla/route` – Routing-API (`10 r/s`, Burst `20`, max. `12` parallele Verbindungen)
- `https://<domain>/photon/api?q=Berlin&lang=de` – Suche (`20 r/s`, Burst `30`, max. `16` parallele Verbindungen)
- `http://127.0.0.1:9090` – Prometheus (nur lokal / SSH-Tunnel)
- `http://127.0.0.1:3000` – Grafana (nur lokal / SSH-Tunnel)

## Automatische OSM-Daten-Updates (DACH / Europa)

```bash
chmod +x scripts/update-osm-data.sh
# DACH (Standard):
./scripts/update-osm-data.sh dach
# Erweiterung auf Europa:
./scripts/update-osm-data.sh europe
```

Empfohlener Cronjob (sonntags 02:00 UTC):

```cron
0 2 * * 0 /opt/cyber-maps-x/server/scripts/update-osm-data.sh dach >> /var/log/cybermaps-update.log 2>&1
```

## DSGVO-Hinweis

- `access_log off` im Reverse Proxy: keine Speicherung von IP-Adressen, Routen oder Standortverläufen.
- `X-Real-IP` und `X-Forwarded-For` werden vor der Weiterleitung an Valhalla und Photon geleert.
- Grafana-Telemetrie (`GF_ANALYTICS_REPORTING_ENABLED=false`) ist deaktiviert.
