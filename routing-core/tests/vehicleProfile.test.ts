import assert from "node:assert/strict";
import { describe, it } from "node:test";
import {
  VehicleProfileStore,
  assertNoSilentAutoFallback,
  assertSameProfileForReroute,
  buildValhallaRouteRequest,
  checkRoadRestriction,
  formatProfileSummary,
  validateVehicleProfile,
  type RoadRestriction,
  type TruckProfile,
  type TruckProfileInput,
  type ValhallaRouteRequest,
} from "../src/index.ts";

const MUNICH = { lat: 48.1351, lon: 11.582 };
const ZURICH = { lat: 47.3769, lon: 8.5417 };
const VIENNA = { lat: 48.2082, lon: 16.3738 };

const VALID_TRUCK_INPUT: TruckProfileInput = {
  id: "truck-40t",
  name: "40t Sattelzug",
  type: "truck",
  heightMeters: 4.0,
  widthMeters: 2.55,
  lengthMeters: 16.5,
  weightTons: 40.0,
  axleLoadTons: 11.5,
  axleCount: 5,
  hazmat: false,
  topSpeedKmh: 80,
  useTruckRoute: 0.85,
};

describe("VehicleProfileValidator (strikte Validierung)", () => {
  it("akzeptiert ein vollständiges Lkw-Profil und friert es unveränderlich ein", () => {
    const res = validateVehicleProfile(VALID_TRUCK_INPUT);
    assert.equal(res.ok, true);
    if (!res.ok) return;
    assert.equal(res.profile.type, "truck");
    assert.equal(Object.isFrozen(res.profile), true);
    assert.match(formatProfileSummary(res.profile), /H 4\.00 m/);
  });

  it("blockiert fehlende Pflichtfelder wie Höhe, Breite, Gewicht und Gefahrgut", () => {
    const res = validateVehicleProfile({
      name: "Unvollständiger Lkw",
      type: "truck",
      heightMeters: null,
      widthMeters: undefined,
      lengthMeters: 12,
      weightTons: null,
      axleLoadTons: 8,
      axleCount: 3,
      hazmat: undefined,
    });
    assert.equal(res.ok, false);
    if (res.ok) return;
    const fields = res.issues.map((i) => i.field);
    assert.ok(fields.includes("heightMeters"));
    assert.ok(fields.includes("widthMeters"));
    assert.ok(fields.includes("weightTons"));
    assert.ok(fields.includes("hazmat"));
  });

  it("weist unplausible Werte, NaN, Infinity, nicht-ganze Achszahl und Achslast > Gewicht ab", () => {
    const res = validateVehicleProfile({
      ...VALID_TRUCK_INPUT,
      heightMeters: Number.NaN,
      widthMeters: Number.POSITIVE_INFINITY,
      weightTons: 18.0,
      axleLoadTons: 20.0,
      axleCount: 4.5,
      topSpeedKmh: 140,
    });
    assert.equal(res.ok, false);
    if (res.ok) return;
    const codes = res.issues.map((i) => i.code);
    assert.ok(codes.includes("OUT_OF_RANGE"));
    assert.ok(codes.includes("AXLE_LOAD_EXCEEDS_WEIGHT"));
    assert.ok(codes.includes("NOT_INTEGER"));
  });

  it("blockiert fehlendes Profil (null) und unbekannte Fahrzeugtypen", () => {
    assert.equal(validateVehicleProfile(null).ok, false);
    assert.equal(validateVehicleProfile(undefined).ok, false);
    const badType = validateVehicleProfile({
      name: "Bike",
      type: "bicycle",
    } as unknown as TruckProfileInput);
    assert.equal(badType.ok, false);
    if (!badType.ok) {
      assert.equal(badType.issues[0]?.code, "INVALID_VEHICLE_TYPE");
    }
  });
});

describe("ValhallaRequestBuilder (kein stiller Rückfall auf Pkw)", () => {
  it("erzeugt für Lkw ausschließlich costing='truck' mit allen Parametern", () => {
    const res = buildValhallaRouteRequest({
      origin: MUNICH,
      waypoints: [VIENNA],
      destination: ZURICH,
      profile: { ...VALID_TRUCK_INPUT, hazmat: true },
    });
    assert.equal(res.ok, true);
    if (!res.ok) return;

    assert.equal(res.value.costing, "truck");
    assert.equal(res.value.language, "de-DE");
    assert.equal(res.value.locations.length, 3);
    assert.equal(res.value.locations[1]?.type, "through");

    const truck = res.value.costing_options.truck;
    assert.equal(truck.height, 4.0);
    assert.equal(truck.width, 2.55);
    assert.equal(truck.length, 16.5);
    assert.equal(truck.weight, 40.0);
    assert.equal(truck.axle_load, 11.5);
    assert.equal(truck.axle_count, 5);
    assert.equal(truck.hazmat, true);
    assert.equal(truck.top_speed, 80);
    assert.equal(truck.use_truck_route, 0.85);
  });

  it("blockiert Lkw-Routing sofort bei unvollständigem Profil (kein auto-Fallback)", () => {
    const res = buildValhallaRouteRequest({
      origin: MUNICH,
      destination: ZURICH,
      profile: { ...VALID_TRUCK_INPUT, heightMeters: null },
    });
    assert.equal(res.ok, false);
    if (res.ok) return;
    assert.equal(res.error.code, "INCOMPLETE_TRUCK_PROFILE");
    assert.match(res.error.message, /Kein Rückfall auf Pkw-Routing/);
  });

  it("fängt einen manipulierten Pkw-Fallback über assertNoSilentAutoFallback ab", () => {
    const truckRes = validateVehicleProfile(VALID_TRUCK_INPUT);
    assert.equal(truckRes.ok, true);
    if (!truckRes.ok) return;

    const fakeAutoRequest: ValhallaRouteRequest = {
      locations: [],
      costing: "auto",
      costing_options: {
        auto: {
          top_speed: 130,
          use_tolls: 0.5,
          use_ferry: 0.5,
          use_highways: 1,
          use_tracks: 0.5,
        },
      },
      units: "kilometers",
      language: "de-DE",
      directions_type: "instructions",
      alternates: 0,
    };

    const guard = assertNoSilentAutoFallback(truckRes.profile, fakeAutoRequest);
    assert.equal(guard.ok, false);
    if (!guard.ok) {
      assert.equal(guard.error.code, "SILENT_FALLBACK_BLOCKED");
    }
  });

  it("verbietet Profilwechsel oder Lockerung bei Neuberechnung (Rerouting)", () => {
    const lockedRes = validateVehicleProfile(VALID_TRUCK_INPUT);
    assert.equal(lockedRes.ok, true);
    if (!lockedRes.ok) return;
    const locked = lockedRes.profile as TruckProfile;

    const relaxed: TruckProfile = { ...locked, heightMeters: 3.5 };
    assert.equal(assertSameProfileForReroute(locked, relaxed), false);

    const rerouteRes = buildValhallaRouteRequest({
      origin: MUNICH,
      destination: ZURICH,
      profile: relaxed,
      lockedProfileForReroute: locked,
    });
    assert.equal(rerouteRes.ok, false);
    if (!rerouteRes.ok) {
      assert.equal(rerouteRes.error.code, "PROFILE_MISMATCH_ON_REROUTE");
    }
  });
});

describe("Strecken- & Brücken-Beschränkungen (Sicherheitstests)", () => {
  it("blockiert einen 4,0-m-Lkw an einer 3,8-m-Brücke", () => {
    const res = validateVehicleProfile(VALID_TRUCK_INPUT);
    assert.equal(res.ok, true);
    if (!res.ok) return;

    const lowBridge: RoadRestriction = {
      id: "bridge-38",
      label: "Bahnunterführung Nord",
      location: { lat: 48.2, lon: 11.4 },
      maxHeightMeters: 3.8,
    };

    const check = checkRoadRestriction(res.profile, lowBridge);
    assert.equal(check.allowed, false);
    assert.match(check.blockingReasons[0] ?? "", /Höhenbegrenzung/);

    const reqRes = buildValhallaRouteRequest({
      origin: MUNICH,
      destination: ZURICH,
      profile: res.profile,
      knownRestrictions: [lowBridge],
    });
    assert.equal(reqRes.ok, false);
    if (!reqRes.ok) {
      assert.equal(reqRes.error.code, "ROUTE_RESTRICTION_VIOLATION");
    }
  });

  it("blockiert Gefahrgut-Lkw auf ADR-gesperrter Tunnelstrecke und warnt bei Anliegerfrei", () => {
    const adrTruckRes = validateVehicleProfile({ ...VALID_TRUCK_INPUT, hazmat: true });
    assert.equal(adrTruckRes.ok, true);
    if (!adrTruckRes.ok) return;

    const tunnel: RoadRestriction = {
      id: "tunnel-adr",
      label: "Tunnel Süd",
      location: { lat: 47.9, lon: 10.9 },
      hazmatForbidden: true,
      destinationOnlyForHgv: true,
    };

    const check = checkRoadRestriction(adrTruckRes.profile, tunnel);
    assert.equal(check.allowed, false);
    assert.ok(check.blockingReasons.some((m) => m.includes("Gefahrgut")));
    assert.ok(check.warnings.some((m) => m.includes("Anlieger")));
  });
});

describe("VehicleProfileStore (Speicherung & Re-Validierung)", () => {
  it("verwaltet mehrere Profile, lehnt ungültige Lkw beim Laden aus JSON ab", () => {
    const store = new VehicleProfileStore();
    const saveAuto = store.save({ id: "car-1", name: "Firmen-Pkw", type: "auto" }, true);
    assert.equal(saveAuto.ok, true);

    const saveTruck = store.save(VALID_TRUCK_INPUT, true);
    assert.equal(saveTruck.ok, true);
    assert.equal(store.getActive()?.id, "truck-40t");

    // Manipuliertes JSON mit unvollständigem Lkw simulieren
    const rawCorrupted = JSON.stringify([
      ...JSON.parse(store.toJson()),
      {
        id: "broken-truck",
        name: "Defekter Lkw",
        type: "truck",
        heightMeters: null,
        widthMeters: 2.5,
        lengthMeters: 12,
        weightTons: 20,
        axleLoadTons: 10,
        axleCount: 3,
        hazmat: false,
      },
    ]);

    const loaded = VehicleProfileStore.fromJson(rawCorrupted);
    assert.equal(loaded.ok, true);
    if (!loaded.ok) return;
    assert.equal(loaded.value.rejectedCount, 1);
    assert.equal(loaded.value.store.getAll().length, 2);
    assert.equal(loaded.value.store.getById("broken-truck"), null);

    // Löschen des aktiven Profils wählt sauber das verbleibende Profil aus
    assert.equal(loaded.value.store.delete("truck-40t"), true);
    assert.equal(loaded.value.store.getActive()?.id, "car-1");
  });
});
