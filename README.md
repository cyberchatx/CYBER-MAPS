# Cyber Maps X™

Produktionsreife 3D-Navigations-App für Pkw und Lkw auf Deutsch – **ohne Werbung, Tracking, Abos oder Kosten**.

## Architektur-Hinweis (Umgebung)

Diese Android-App ist als **native Kotlin- und Jetpack-Compose-App** umgesetzt (inkl. Room-Datenbank, Foreground-GPS-Service, nativer Android `TextToSpeech`-Sprachausgabe und eingebetteter **MapLibre GL JS 3D-Karte** mit OpenFreeMap + Mapterhorn-Gelände). Der selbst hostbare Server-Stack liegt vollständig produktionsbereit unter `server/` (`docker-compose.yml`).

### Kernkomponenten

| Schicht | Umsetzung |
|---|---|
| **UI & Design** | Jetpack Compose + Material 3, dunkles Cyber-HUD mit Neon-Akzenten, Space Grotesk & JetBrains Mono, große Tasten (≥ 48 dp), keine Texteingabe während der Fahrt |
| **3D-Karte & Gelände** | MapLibre GL JS (WebView) mit **OpenFreeMap** (Tag `liberty` / Nacht `dark`), **Mapterhorn** 3D-Terrain (`raster-dem`), 3D-Gebäuden (`fill-extrusion`) & Offline-Canvas-Fallback |
| **Routing-Sicherheit** | `VehicleProfileValidator` + `RoutingSafetyGuard` + `ValhallaRequestBuilder` (`costing = "truck"` mit `height`, `width`, `length`, `weight`, `axle_load`, `axle_count`, `hazmat`, `top_speed`, `use_truck_route`) |
| **Suche & POIs** | Photon Geocoder (DACH / Europa konfigurierbar), Zwischenstopps, Favoriten, Overpass-API für Lkw-Parkplätze, Rastplätze und Tankstellen entlang der Route |
| **Live-Navigation** | `NavigationForegroundService` (`foregroundServiceType="location"`), GPS-Kalman-/Outlier-Filter, Map-Matching, automatische Neuberechnung mit identischem Profil, `GermanTtsManager` |
| **Lenkzeit-Assistent** | Warnung nach 4,5 h Lenkzeit für 45 Min. Pause (nur Assistenz, ersetzt keinen Tachographen) |
| **Offline & DSGVO** | Lokale Room-Datenbank (`vehicles`, `favorites`, `cached_routes`), DataStore-Einstellungen, `allowBackup="false"`, `access_log off` im Nginx-Proxy |

## Unverhandelbare Sicherheitsregeln

1. **Keine Lkw-Route ohne vollständiges, validiertes Profil** (Höhe, Breite, Länge, Gewicht, Achslast, Achszahl, Höchstgeschwindigkeit).
2. **Kein stiller Rückfall auf Pkw-Routing (`auto`)** bei Fehlern oder nicht auffindbarer Route.
3. **Neuberechnungen** verwenden stets exakt das gelockte Ausgangs-Fahrzeugprofil.
4. **Keine Lockerung von Maßen**: Wenn keine zulässige Lkw-Route existiert, wird dies klar gemeldet.
5. **Anlieger-/Ziel-Beschränkungen** (`hgv=destination`, `Anlieger frei`) werden deutlich gewarnt.
6. **Hinweis**: Kartendaten können lückenhaft sein – Verkehrsschilder und Brückenbeschilderung haben stets Vorrang.

## Server-Stack starten (Docker Compose)

```bash
cd server
cp .env.example .env
# TLS-Zertifikate nach server/certs/fullchain.pem & privkey.pem legen
docker compose up -d
# Optional auf Europa erweitern:
./scripts/update-osm-data.sh europe
```

Konfigurierbare Server-URLs in der App unter **Einstellungen**:
- Valhalla Standard: `https://valhalla1.openstreetmap.de` (bzw. `https://nav.example.org/valhalla`)
- Photon Standard: `https://photon.komoot.io` (bzw. `https://nav.example.org/photon`)
- OpenFreeMap Tag/Nacht: `https://tiles.openfreemap.org/styles/liberty` | `dark`
- Mapterhorn 3D-Terrain: `https://tiles.mapterhorn.com/tilejson.json`
- Overpass API (Lkw-POIs): `https://overpass-api.de/api/interpreter`

## Tests & Build

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Release & Store-Veröffentlichung (Google Play)

1. `versionCode` / `versionName` in `app/build.gradle.kts` erhöhen.
2. Signierte AAB erzeugen (`./gradlew :app:bundleRelease` über Keystore-Secrets).
3. Play-Console-Checkliste: Datensicherheit („Keine Daten erhoben / geteilt“), Foreground-Service-Begründung (`location` für Turn-by-Turn-Navigation), keine Werbung/In-App-Käufe.

## Pflicht-Quellenangaben

- Kartendaten: © OpenStreetMap-Mitwirkende (ODbL)
- Vektorkarten: OpenFreeMap
- 3D-Geländedaten: Mapterhorn
- Karten-Engine: MapLibre GL JS
- Routing: Valhalla
- Suche: Photon (Komoot)
- POIs: Overpass API
