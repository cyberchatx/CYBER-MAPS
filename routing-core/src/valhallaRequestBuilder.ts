import {
  DEFAULT_AVOID_OPTIONS,
  type GeoPoint,
  type Result,
  type RoadRestriction,
  type RouteAvoidOptions,
  type ValhallaLocation,
  type ValhallaRouteRequest,
  type VehicleProfile,
  type VehicleProfileInput,
} from "./types.ts";
import {
  assertSameProfileForReroute,
  checkRoadRestriction,
  validateVehicleProfile,
} from "./vehicleProfileValidator.ts";

function isValidCoordinate(point: GeoPoint): boolean {
  return (
    Number.isFinite(point.lat) &&
    Number.isFinite(point.lon) &&
    point.lat >= -90 &&
    point.lat <= 90 &&
    point.lon >= -180 &&
    point.lon <= 180
  );
}

/**
 * Erstellt die strikt typisierte Valhalla-/route-Anfrage.
 *
 * NICHT VERHANDELBARE SICHERHEITSREGELN:
 * - Ein fehlendes oder unvollständiges Lkw-Profil bricht die Anfrage sofort ab.
 * - Für Lkw-Profile wird ausschließlich costing="truck" mit allen Pflichtfeldern erzeugt.
 * - Ein stiller Rückfall auf costing="auto" ist technisch ausgeschlossen.
 */
export function buildValhallaRouteRequest(params: {
  readonly origin: GeoPoint;
  readonly waypoints?: readonly GeoPoint[];
  readonly destination: GeoPoint;
  readonly profile: VehicleProfile | VehicleProfileInput | null | undefined;
  readonly avoid?: RouteAvoidOptions;
  readonly lockedProfileForReroute?: VehicleProfile;
  readonly knownRestrictions?: readonly RoadRestriction[];
}): Result<ValhallaRouteRequest> {
  const validation = validateVehicleProfile(params.profile);
  if (!validation.ok) {
    const isTruck = params.profile?.type === "truck";
    return {
      ok: false,
      error: {
        code:
          params.profile == null
            ? "MISSING_PROFILE"
            : isTruck
              ? "INCOMPLETE_TRUCK_PROFILE"
              : "INVALID_AUTO_PROFILE",
        message: isTruck
          ? "Lkw-Route blockiert: Unvollständiges oder ungültiges Fahrzeugprofil. Kein Rückfall auf Pkw-Routing."
          : "Routenberechnung blockiert: Ungültiges Fahrzeugprofil.",
        issues: validation.issues,
      },
    };
  }

  const profile = validation.profile;

  if (
    params.lockedProfileForReroute !== undefined &&
    !assertSameProfileForReroute(params.lockedProfileForReroute, profile)
  ) {
    return {
      ok: false,
      error: {
        code: "PROFILE_MISMATCH_ON_REROUTE",
        message:
          "Neuberechnung blockiert: Das Fahrzeugprofil darf während der Fahrt weder gewechselt noch gelockert werden.",
      },
    };
  }

  if (params.knownRestrictions && params.knownRestrictions.length > 0) {
    for (const restriction of params.knownRestrictions) {
      const check = checkRoadRestriction(profile, restriction);
      if (!check.allowed) {
        return {
          ok: false,
          error: {
            code: "ROUTE_RESTRICTION_VIOLATION",
            message: check.blockingReasons.join(" "),
          },
        };
      }
    }
  }

  const waypoints = params.waypoints ?? [];
  const allPoints = [params.origin, ...waypoints, params.destination];
  for (const pt of allPoints) {
    if (!isValidCoordinate(pt)) {
      return {
        ok: false,
        error: {
          code: "INVALID_COORDINATE",
          message: "Ungültige GPS-Koordinate in Start, Zwischenstopp oder Ziel.",
        },
      };
    }
  }

  const locations: ValhallaLocation[] = [
    { lat: params.origin.lat, lon: params.origin.lon, type: "break" },
    ...waypoints.map((w): ValhallaLocation => ({ lat: w.lat, lon: w.lon, type: "through" })),
    { lat: params.destination.lat, lon: params.destination.lon, type: "break" },
  ];

  const avoid = params.avoid ?? DEFAULT_AVOID_OPTIONS;
  const alternates = avoid.includeAlternates ? 2 : 0;

  if (profile.type === "truck") {
    const request: ValhallaRouteRequest = {
      locations,
      costing: "truck",
      costing_options: {
        truck: {
          height: profile.heightMeters,
          width: profile.widthMeters,
          length: profile.lengthMeters,
          weight: profile.weightTons,
          axle_load: profile.axleLoadTons,
          axle_count: profile.axleCount,
          hazmat: profile.hazmat,
          top_speed: profile.topSpeedKmh,
          use_truck_route: profile.useTruckRoute,
          use_tolls: avoid.avoidTolls ? 0.0 : 0.5,
          use_ferry: avoid.avoidFerries ? 0.0 : 0.5,
          use_highways: avoid.avoidHighways ? 0.0 : 1.0,
          use_tracks: avoid.avoidUnpaved ? 0.0 : 0.2,
          destination_only_penalty: 300.0,
          private_access_penalty: 600.0,
        },
      },
      units: "kilometers",
      language: "de-DE",
      directions_type: "instructions",
      alternates,
    };

    return { ok: true, value: request };
  }

  const request: ValhallaRouteRequest = {
    locations,
    costing: "auto",
    costing_options: {
      auto: {
        top_speed: profile.topSpeedKmh,
        use_tolls: avoid.avoidTolls ? 0.0 : 0.5,
        use_ferry: avoid.avoidFerries ? 0.0 : 0.5,
        use_highways: avoid.avoidHighways ? 0.0 : 1.0,
        use_tracks: avoid.avoidUnpaved ? 0.0 : 0.5,
      },
    },
    units: "kilometers",
    language: "de-DE",
    directions_type: "instructions",
    alternates,
  };

  return { ok: true, value: request };
}

/**
 * Zusätzliche Laufzeit-Sicherung: Prüft vor dem Absenden einer fertigen Payload,
 * dass ein Lkw-Profil tatsächlich als costing="truck" und niemals als "auto" gesendet wird.
 */
export function assertNoSilentAutoFallback(
  profile: VehicleProfile,
  request: ValhallaRouteRequest,
): Result<ValhallaRouteRequest> {
  if (profile.type === "truck" && request.costing !== "truck") {
    return {
      ok: false,
      error: {
        code: "SILENT_FALLBACK_BLOCKED",
        message: "Sicherheitsabbruch: Stiller Rückfall von Lkw- auf Pkw-Routing wurde verhindert.",
      },
    };
  }
  return { ok: true, value: request };
}
