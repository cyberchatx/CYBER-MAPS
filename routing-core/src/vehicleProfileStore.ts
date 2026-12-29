import type {
  Result,
  RoutingError,
  VehicleProfile,
  VehicleProfileInput,
} from "./types.ts";
import { validateVehicleProfile } from "./vehicleProfileValidator.ts";

/**
 * Unveränderliche Fahrzeugprofil-Verwaltung für mehrere Pkw- und Lkw-Profile.
 * - Akzeptiert ausschließlich streng validierte Profile.
 * - Re-validiert auch beim Laden aus JSON-Speicher, damit manipulierte oder
 *   unvollständige Lkw-Einträge niemals unbemerkt ins Routing gelangen.
 */
export class VehicleProfileStore {
  private profiles: VehicleProfile[] = [];

  constructor(initialProfiles: readonly VehicleProfileInput[] = []) {
    for (const item of initialProfiles) {
      this.save(item, item.isActive ?? false);
    }
  }

  getAll(): readonly VehicleProfile[] {
    return Object.freeze([...this.profiles]);
  }

  getActive(): VehicleProfile | null {
    return this.profiles.find((p) => p.isActive) ?? null;
  }

  getById(id: string): VehicleProfile | null {
    return this.profiles.find((p) => p.id === id) ?? null;
  }

  save(input: VehicleProfileInput, setActive = false): Result<VehicleProfile, RoutingError> {
    const validation = validateVehicleProfile(input);
    if (!validation.ok) {
      return {
        ok: false,
        error: {
          code: input.type === "truck" ? "INCOMPLETE_TRUCK_PROFILE" : "INVALID_AUTO_PROFILE",
          message: "Profil konnte nicht gespeichert werden: Pflichtangaben unvollständig oder ungültig.",
          issues: validation.issues,
        },
      };
    }

    const validated = validation.profile;
    const existsIndex = this.profiles.findIndex((p) => p.id === validated.id);
    const shouldActivate = setActive || validated.isActive || this.profiles.length === 0;

    const updatedList =
      existsIndex >= 0
        ? this.profiles.map((p, idx) => (idx === existsIndex ? validated : p))
        : [...this.profiles, validated];

    this.profiles = updatedList.map((p) =>
      Object.freeze({
        ...p,
        isActive: shouldActivate ? p.id === validated.id : p.isActive,
      }),
    );

    const saved = this.getById(validated.id)!;
    return { ok: true, value: saved };
  }

  activate(id: string): Result<VehicleProfile, RoutingError> {
    const target = this.getById(id);
    if (!target) {
      return {
        ok: false,
        error: {
          code: "MISSING_PROFILE",
          message: `Fahrzeugprofil '${id}' wurde nicht gefunden.`,
        },
      };
    }

    const recheck = validateVehicleProfile(target);
    if (!recheck.ok) {
      return {
        ok: false,
        error: {
          code: target.type === "truck" ? "INCOMPLETE_TRUCK_PROFILE" : "INVALID_AUTO_PROFILE",
          message: "Profil kann nicht aktiviert werden: Validierung fehlgeschlagen.",
          issues: recheck.issues,
        },
      };
    }

    this.profiles = this.profiles.map((p) =>
      Object.freeze({ ...p, isActive: p.id === id }),
    );

    return { ok: true, value: this.getById(id)! };
  }

  delete(id: string): boolean {
    const before = this.profiles.length;
    const remaining = this.profiles.filter((p) => p.id !== id);
    if (remaining.length === before) return false;

    const hadActive = remaining.some((p) => p.isActive);
    this.profiles =
      !hadActive && remaining.length > 0
        ? remaining.map((p, idx) => Object.freeze({ ...p, isActive: idx === 0 }))
        : remaining;
    return true;
  }

  toJson(): string {
    return JSON.stringify(this.profiles);
  }

  /**
   * Lädt Profile aus JSON und verwirft ungültige/unvollständige Einträge mit klarem Fehlerbericht,
   * statt sie stillschweigend zu akzeptieren oder auf Pkw zu konvertieren.
   */
  static fromJson(rawJson: string): Result<{ store: VehicleProfileStore; rejectedCount: number }> {
    let parsed: unknown;
    try {
      parsed = JSON.parse(rawJson);
    } catch {
      return {
        ok: false,
        error: {
          code: "MISSING_PROFILE",
          message: "Gespeicherte Fahrzeugprofile sind kein gültiges JSON.",
        },
      };
    }

    if (!Array.isArray(parsed)) {
      return {
        ok: false,
        error: {
          code: "MISSING_PROFILE",
          message: "Gespeicherte Fahrzeugprofile müssen als Array vorliegen.",
        },
      };
    }

    const store = new VehicleProfileStore();
    let rejectedCount = 0;

    for (const item of parsed) {
      if (typeof item !== "object" || item === null) {
        rejectedCount++;
        continue;
      }
      const res = store.save(item as VehicleProfileInput, Boolean((item as { isActive?: unknown }).isActive));
      if (!res.ok) {
        rejectedCount++;
      }
    }

    return { ok: true, value: { store, rejectedCount } };
  }
}
