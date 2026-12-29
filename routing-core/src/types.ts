export interface GeoPoint {
  readonly lat: number;
  readonly lon: number;
}

export type VehicleType = "auto" | "truck";

export interface BaseVehicleProfile {
  readonly id: string;
  readonly name: string;
  readonly type: VehicleType;
  readonly topSpeedKmh: number;
  readonly isActive: boolean;
  readonly updatedAtMillis: number;
}

export interface AutoProfile extends BaseVehicleProfile {
  readonly type: "auto";
}

export interface TruckProfile extends BaseVehicleProfile {
  readonly type: "truck";
  readonly heightMeters: number;
  readonly widthMeters: number;
  readonly lengthMeters: number;
  readonly weightTons: number;
  readonly axleLoadTons: number;
  readonly axleCount: number;
  readonly hazmat: boolean;
  readonly useTruckRoute: number;
}

export type VehicleProfile = AutoProfile | TruckProfile;

export interface TruckProfileInput {
  readonly id?: string;
  readonly name: string;
  readonly type: "truck";
  readonly heightMeters: number | null | undefined;
  readonly widthMeters: number | null | undefined;
  readonly lengthMeters: number | null | undefined;
  readonly weightTons: number | null | undefined;
  readonly axleLoadTons: number | null | undefined;
  readonly axleCount: number | null | undefined;
  readonly hazmat: boolean | null | undefined;
  readonly topSpeedKmh?: number | null | undefined;
  readonly useTruckRoute?: number | null | undefined;
  readonly isActive?: boolean;
  readonly updatedAtMillis?: number;
}

export interface AutoProfileInput {
  readonly id?: string;
  readonly name: string;
  readonly type: "auto";
  readonly topSpeedKmh?: number | null | undefined;
  readonly isActive?: boolean;
  readonly updatedAtMillis?: number;
}

export type VehicleProfileInput = AutoProfileInput | TruckProfileInput;

export interface RouteAvoidOptions {
  readonly avoidTolls: boolean;
  readonly avoidFerries: boolean;
  readonly avoidHighways: boolean;
  readonly avoidUnpaved: boolean;
  readonly includeAlternates: boolean;
}

export interface ValidationIssue {
  readonly field: string;
  readonly code:
    | "MISSING_PROFILE"
    | "EMPTY_NAME"
    | "INVALID_VEHICLE_TYPE"
    | "OUT_OF_RANGE"
    | "MISSING_REQUIRED_FIELD"
    | "NOT_INTEGER"
    | "AXLE_LOAD_EXCEEDS_WEIGHT"
    | "MISSING_HAZMAT_FLAG";
  readonly message: string;
}

export type ValidationResult<T extends VehicleProfile = VehicleProfile> =
  | { readonly ok: true; readonly profile: T }
  | { readonly ok: false; readonly issues: readonly ValidationIssue[] };

export interface RoutingError {
  readonly code:
    | "MISSING_PROFILE"
    | "INCOMPLETE_TRUCK_PROFILE"
    | "INVALID_AUTO_PROFILE"
    | "INVALID_COORDINATE"
    | "PROFILE_MISMATCH_ON_REROUTE"
    | "ROUTE_RESTRICTION_VIOLATION"
    | "SILENT_FALLBACK_BLOCKED";
  readonly message: string;
  readonly issues?: readonly ValidationIssue[];
}

export type Result<T, E = RoutingError> =
  | { readonly ok: true; readonly value: T }
  | { readonly ok: false; readonly error: E };

export interface RoadRestriction {
  readonly id: string;
  readonly label: string;
  readonly location: GeoPoint;
  readonly maxHeightMeters?: number;
  readonly maxWidthMeters?: number;
  readonly maxLengthMeters?: number;
  readonly maxWeightTons?: number;
  readonly maxAxleLoadTons?: number;
  readonly hazmatForbidden?: boolean;
  readonly destinationOnlyForHgv?: boolean;
}

export interface RestrictionCheckResult {
  readonly allowed: boolean;
  readonly blockingReasons: readonly string[];
  readonly warnings: readonly string[];
}

export interface ValhallaLocation {
  readonly lat: number;
  readonly lon: number;
  readonly type: "break" | "through";
}

export interface ValhallaAutoCostingOptions {
  readonly top_speed: number;
  readonly use_tolls: number;
  readonly use_ferry: number;
  readonly use_highways: number;
  readonly use_tracks: number;
}

export interface ValhallaTruckCostingOptions {
  readonly height: number;
  readonly width: number;
  readonly length: number;
  readonly weight: number;
  readonly axle_load: number;
  readonly axle_count: number;
  readonly hazmat: boolean;
  readonly top_speed: number;
  readonly use_truck_route: number;
  readonly use_tolls: number;
  readonly use_ferry: number;
  readonly use_highways: number;
  readonly use_tracks: number;
  readonly destination_only_penalty: number;
  readonly private_access_penalty: number;
}

export type ValhallaRouteRequest =
  | {
      readonly locations: readonly ValhallaLocation[];
      readonly costing: "auto";
      readonly costing_options: { readonly auto: ValhallaAutoCostingOptions };
      readonly units: "kilometers";
      readonly language: "de-DE";
      readonly directions_type: "instructions";
      readonly alternates: number;
    }
  | {
      readonly locations: readonly ValhallaLocation[];
      readonly costing: "truck";
      readonly costing_options: { readonly truck: ValhallaTruckCostingOptions };
      readonly units: "kilometers";
      readonly language: "de-DE";
      readonly directions_type: "instructions";
      readonly alternates: number;
    };

export const DEFAULT_TRUCK_TOP_SPEED_KMH = 80;
export const DEFAULT_AUTO_TOP_SPEED_KMH = 130;
export const DEFAULT_USE_TRUCK_ROUTE = 0.85;
export const DEFAULT_AVOID_OPTIONS: RouteAvoidOptions = Object.freeze({
  avoidTolls: false,
  avoidFerries: false,
  avoidHighways: false,
  avoidUnpaved: true,
  includeAlternates: true,
});
