import {
  DEFAULT_AUTO_TOP_SPEED_KMH,
  DEFAULT_TRUCK_TOP_SPEED_KMH,
  DEFAULT_USE_TRUCK_ROUTE,
  type AutoProfile,
  type RestrictionCheckResult,
  type RoadRestriction,
  type TruckProfile,
  type ValidationIssue,
  type ValidationResult,
  type VehicleProfile,
  type VehicleProfileInput,
} from "./types.ts";

export const VEHICLE_LIMITS = Object.freeze({
  autoTopSpeedMin: 20,
  autoTopSpeedMax: 250,
  truckTopSpeedMin: 20,
  truckTopSpeedMax: 120,
  heightMin: 0.1,
  heightMax: 6.0,
  widthMin: 0.1,
  widthMax: 4.0,
  lengthMin: 0.1,
  lengthMax: 35.0,
  weightMin: 0.1,
  weightMax: 100.0,
  axleLoadMin: 0.1,
  axleLoadMax: 25.0,
  axleCountMin: 2,
  axleCountMax: 20,
  useTruckRouteMin: 0.0,
  useTruckRouteMax: 1.0,
});

function isFiniteNumber(value: unknown): value is number {
  return typeof value === "number" && Number.isFinite(value);
}

function generateId(prefix: string): string {
  const rand =
    typeof globalThis.crypto?.randomUUID === "function"
      ? globalThis.crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
  return `${prefix}-${rand}`;
}

function validateRange(
  issues: ValidationIssue[],
  field: string,
  label: string,
  raw: unknown,
  min: number,
  max: number,
): raw is number {
  if (raw === null || raw === undefined) {
    issues.push({
      field,
      code: "MISSING_REQUIRED_FIELD",
      message: `${label} ist ein Pflichtfeld (${min}–${max}).`,
    });
    return false;
  }
  if (!isFiniteNumber(raw) || raw < min || raw > max) {
    issues.push({
      field,
      code: "OUT_OF_RANGE",
      message: `${label} muss zwischen ${min} und ${max} liegen.`,
    });
    return false;
  }
  return true;
}

/**
 * Validiert ein Fahrzeugprofil strikt und liefert bei Erfolg ein unveränderliches,
 * vollständig typisiertes Objekt zurück. Für Lkw-Profile werden sämtliche Pflichtfelder
 * inklusive Gefahrgut-Flag geprüft – ein stilles Auslassen oder Rückfallen auf Pkw ist ausgeschlossen.
 */
export function validateVehicleProfile(
  input: VehicleProfileInput | VehicleProfile | null | undefined,
): ValidationResult {
  if (input === null || input === undefined) {
    return {
      ok: false,
      issues: [
        {
          field: "profile",
          code: "MISSING_PROFILE",
          message: "Kein aktives Fahrzeugprofil ausgewählt.",
        },
      ],
    };
  }

  const issues: ValidationIssue[] = [];
  const trimmedName = typeof input.name === "string" ? input.name.trim() : "";
  if (trimmedName.length === 0) {
    issues.push({
      field: "name",
      code: "EMPTY_NAME",
      message: "Fahrzeugname darf nicht leer sein.",
    });
  }

  if (input.type === "auto") {
    const rawSpeed = input.topSpeedKmh ?? DEFAULT_AUTO_TOP_SPEED_KMH;
    validateRange(
      issues,
      "topSpeedKmh",
      "Höchstgeschwindigkeit Pkw (km/h)",
      rawSpeed,
      VEHICLE_LIMITS.autoTopSpeedMin,
      VEHICLE_LIMITS.autoTopSpeedMax,
    );

    if (issues.length > 0) {
      return { ok: false, issues };
    }

    const autoProfile: AutoProfile = Object.freeze({
      id: input.id && input.id.trim().length > 0 ? input.id.trim() : generateId("auto"),
      name: trimmedName,
      type: "auto",
      topSpeedKmh: rawSpeed,
      isActive: Boolean(input.isActive),
      updatedAtMillis: input.updatedAtMillis ?? Date.now(),
    });
    return { ok: true, profile: autoProfile };
  }

  if (input.type === "truck") {
    const validHeight = validateRange(
      issues,
      "heightMeters",
      "Höhe (m)",
      input.heightMeters,
      VEHICLE_LIMITS.heightMin,
      VEHICLE_LIMITS.heightMax,
    );
    const validWidth = validateRange(
      issues,
      "widthMeters",
      "Breite (m)",
      input.widthMeters,
      VEHICLE_LIMITS.widthMin,
      VEHICLE_LIMITS.widthMax,
    );
    const validLength = validateRange(
      issues,
      "lengthMeters",
      "Länge (m)",
      input.lengthMeters,
      VEHICLE_LIMITS.lengthMin,
      VEHICLE_LIMITS.lengthMax,
    );
    const validWeight = validateRange(
      issues,
      "weightTons",
      "Gesamtgewicht (t)",
      input.weightTons,
      VEHICLE_LIMITS.weightMin,
      VEHICLE_LIMITS.weightMax,
    );
    const validAxleLoad = validateRange(
      issues,
      "axleLoadTons",
      "Achslast (t)",
      input.axleLoadTons,
      VEHICLE_LIMITS.axleLoadMin,
      VEHICLE_LIMITS.axleLoadMax,
    );

    if (
      validWeight &&
      validAxleLoad &&
      (input.axleLoadTons as number) > (input.weightTons as number)
    ) {
      issues.push({
        field: "axleLoadTons",
        code: "AXLE_LOAD_EXCEEDS_WEIGHT",
        message: "Achslast darf das Gesamtgewicht nicht übersteigen.",
      });
    }

    const rawAxleCount = input.axleCount;
    const validAxleCountRange = validateRange(
      issues,
      "axleCount",
      "Achszahl",
      rawAxleCount,
      VEHICLE_LIMITS.axleCountMin,
      VEHICLE_LIMITS.axleCountMax,
    );
    if (validAxleCountRange && !Number.isInteger(rawAxleCount)) {
      issues.push({
        field: "axleCount",
        code: "NOT_INTEGER",
        message: "Achszahl muss eine ganze Zahl sein.",
      });
    }

    // Gefahrgut muss explizit boolean sein (true/false) – niemals stillschweigend raten.
    if (typeof input.hazmat !== "boolean") {
      issues.push({
        field: "hazmat",
        code: "MISSING_HAZMAT_FLAG",
        message: "Gefahrgut-Angabe (ja/nein) muss explizit festgelegt werden.",
      });
    }

    const rawSpeed = input.topSpeedKmh ?? DEFAULT_TRUCK_TOP_SPEED_KMH;
    validateRange(
      issues,
      "topSpeedKmh",
      "Höchstgeschwindigkeit Lkw (km/h)",
      rawSpeed,
      VEHICLE_LIMITS.truckTopSpeedMin,
      VEHICLE_LIMITS.truckTopSpeedMax,
    );

    const rawUseTruckRoute = input.useTruckRoute ?? DEFAULT_USE_TRUCK_ROUTE;
    validateRange(
      issues,
      "useTruckRoute",
      "Lkw-Routenpräferenz",
      rawUseTruckRoute,
      VEHICLE_LIMITS.useTruckRouteMin,
      VEHICLE_LIMITS.useTruckRouteMax,
    );

    if (issues.length > 0 || !validHeight || !validWidth || !validLength || !validWeight || !validAxleLoad) {
      return { ok: false, issues };
    }

    const truckProfile: TruckProfile = Object.freeze({
      id: input.id && input.id.trim().length > 0 ? input.id.trim() : generateId("truck"),
      name: trimmedName,
      type: "truck",
      heightMeters: input.heightMeters as number,
      widthMeters: input.widthMeters as number,
      lengthMeters: input.lengthMeters as number,
      weightTons: input.weightTons as number,
      axleLoadTons: input.axleLoadTons as number,
      axleCount: input.axleCount as number,
      hazmat: input.hazmat as boolean,
      topSpeedKmh: rawSpeed,
      useTruckRoute: rawUseTruckRoute,
      isActive: Boolean(input.isActive),
      updatedAtMillis: input.updatedAtMillis ?? Date.now(),
    });
    return { ok: true, profile: truckProfile };
  }

  return {
    ok: false,
    issues: [
      {
        field: "type",
        code: "INVALID_VEHICLE_TYPE",
        message: "Ungültiger Fahrzeugtyp. Erlaubt sind ausschließlich 'auto' oder 'truck'.",
      },
    ],
  };
}

/**
 * Sicherheitsprüfung für Neuberechnungen (Rerouting):
 * Verhindert, dass bei einer Neuberechnung der Fahrzeugtyp gewechselt oder
 * Lkw-Maße / Gefahrgut-Restriktionen gelockert werden.
 */
export function assertSameProfileForReroute(
  lockedProfile: VehicleProfile,
  candidateProfile: VehicleProfile,
): boolean {
  if (lockedProfile.id !== candidateProfile.id) return false;
  if (lockedProfile.type !== candidateProfile.type) return false;

  if (lockedProfile.type === "truck" && candidateProfile.type === "truck") {
    return (
      lockedProfile.heightMeters === candidateProfile.heightMeters &&
      lockedProfile.widthMeters === candidateProfile.widthMeters &&
      lockedProfile.lengthMeters === candidateProfile.lengthMeters &&
      lockedProfile.weightTons === candidateProfile.weightTons &&
      lockedProfile.axleLoadTons === candidateProfile.axleLoadTons &&
      lockedProfile.axleCount === candidateProfile.axleCount &&
      lockedProfile.hazmat === candidateProfile.hazmat &&
      lockedProfile.topSpeedKmh === candidateProfile.topSpeedKmh &&
      lockedProfile.useTruckRoute === candidateProfile.useTruckRoute
    );
  }

  return lockedProfile.topSpeedKmh === candidateProfile.topSpeedKmh;
}

/**
 * Prüft ein einzelnes Straßen-/Brücken-Hindernis gegen ein validiertes Fahrzeugprofil.
 * Beispiel: Ein 4,0-m-Lkw wird an einer 3,8-m-Brücke strikt blockiert.
 */
export function checkRoadRestriction(
  profile: VehicleProfile,
  restriction: RoadRestriction,
): RestrictionCheckResult {
  if (profile.type === "auto") {
    return { allowed: true, blockingReasons: [], warnings: [] };
  }

  const blockingReasons: string[] = [];
  const warnings: string[] = [];

  if (
    restriction.maxHeightMeters !== undefined &&
    profile.heightMeters > restriction.maxHeightMeters
  ) {
    blockingReasons.push(
      `Höhenbegrenzung verletzt (${restriction.label}): Lkw ${profile.heightMeters.toFixed(2)} m > Limit ${restriction.maxHeightMeters.toFixed(2)} m.`,
    );
  }
  if (
    restriction.maxWidthMeters !== undefined &&
    profile.widthMeters > restriction.maxWidthMeters
  ) {
    blockingReasons.push(
      `Breitenbegrenzung verletzt (${restriction.label}): Lkw ${profile.widthMeters.toFixed(2)} m > Limit ${restriction.maxWidthMeters.toFixed(2)} m.`,
    );
  }
  if (
    restriction.maxLengthMeters !== undefined &&
    profile.lengthMeters > restriction.maxLengthMeters
  ) {
    blockingReasons.push(
      `Längenbegrenzung verletzt (${restriction.label}): Lkw ${profile.lengthMeters.toFixed(1)} m > Limit ${restriction.maxLengthMeters.toFixed(1)} m.`,
    );
  }
  if (
    restriction.maxWeightTons !== undefined &&
    profile.weightTons > restriction.maxWeightTons
  ) {
    blockingReasons.push(
      `Gewichtsbegrenzung verletzt (${restriction.label}): Lkw ${profile.weightTons.toFixed(1)} t > Limit ${restriction.maxWeightTons.toFixed(1)} t.`,
    );
  }
  if (
    restriction.maxAxleLoadTons !== undefined &&
    profile.axleLoadTons > restriction.maxAxleLoadTons
  ) {
    blockingReasons.push(
      `Achslastbegrenzung verletzt (${restriction.label}): Lkw ${profile.axleLoadTons.toFixed(1)} t > Limit ${restriction.maxAxleLoadTons.toFixed(1)} t.`,
    );
  }
  if (restriction.hazmatForbidden === true && profile.hazmat) {
    blockingReasons.push(
      `Gefahrgut-Durchfahrtsverbot (${restriction.label}): Strecke für ADR-Transporte gesperrt.`,
    );
  }
  if (restriction.destinationOnlyForHgv === true) {
    warnings.push(
      `Lkw-Fahrverbot (${restriction.label}) – nur für Anlieger / Zielverkehr freigegeben. Verkehrsschilder haben Vorrang!`,
    );
  }

  return {
    allowed: blockingReasons.length === 0,
    blockingReasons,
    warnings,
  };
}

export function formatProfileSummary(profile: VehicleProfile): string {
  if (profile.type === "auto") {
    return `Pkw · max. ${profile.topSpeedKmh} km/h`;
  }
  const adr = profile.hazmat ? " · ADR" : "";
  return `Lkw · H ${profile.heightMeters.toFixed(2)} m · B ${profile.widthMeters.toFixed(2)} m · L ${profile.lengthMeters.toFixed(1)} m · ${profile.weightTons.toFixed(1)} t · ${profile.axleLoadTons.toFixed(1)} t/A · ${profile.axleCount}A${adr}`;
}
