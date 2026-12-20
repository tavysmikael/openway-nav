export type Point = [longitude: number, latitude: number];
export type Maneuver = { instruction: string; start: number; end: number; seconds: number };
export type Route = { shape: Point[]; kilometers: number; seconds: number; maneuvers: Maneuver[] };
export type Plan = { origin: Point; destination: Point; route: Route };

export function isPoint(value: unknown): value is Point {
  return Array.isArray(value) && value.length === 2 &&
    typeof value[0] === "number" && Math.abs(value[0]) <= 180 &&
    typeof value[1] === "number" && Math.abs(value[1]) <= 90;
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isRoute(value: unknown): value is Route {
  if (!isObject(value)) return false;
  const { shape, kilometers, seconds, maneuvers } = value;
  if (!Array.isArray(shape) || shape.length < 2 || !shape.every(isPoint) ||
      typeof kilometers !== "number" || !Number.isFinite(kilometers) || kilometers < 0 ||
      typeof seconds !== "number" || !Number.isFinite(seconds) || seconds <= 0 ||
      !Array.isArray(maneuvers) || maneuvers.length === 0) return false;
  return maneuvers.every((step: unknown) => isObject(step) &&
    typeof step.instruction === "string" && typeof step.start === "number" &&
    typeof step.end === "number" && Number.isInteger(step.start) && Number.isInteger(step.end) &&
    step.start >= 0 && step.end >= step.start && step.end < shape.length &&
    typeof step.seconds === "number" && Number.isFinite(step.seconds) && step.seconds >= 0);
}

export function readPlan(serialized: string | null): Plan | null {
  if (!serialized) return null;
  try {
    const value: unknown = JSON.parse(serialized);
    if (isObject(value) && value.version === 1 && isPoint(value.origin) &&
        isPoint(value.destination) && isRoute(value.route)) {
      return { origin: value.origin, destination: value.destination, route: value.route };
    }
  } catch { /* An invalid saved route is not opened. */ }
  return null;
}

export function decodePolyline6(encoded: string): Point[] {
  let index = 0, lat = 0, lon = 0;
  const points: Point[] = [];
  function delta() {
    let total = 0;
    for (let shift = 0; shift <= 30; shift += 5) {
      const group = encoded.charCodeAt(index++) - 63;
      if (!(group >= 0 && group <= 63)) break;
      total += (group & 31) * 2 ** shift;
      if (group < 32) return total % 2 ? -(total + 1) / 2 : total / 2;
    }
    throw new Error("Geometria Valhalla inválida");
  }
  while (index < encoded.length) {
    lat += delta();
    lon += delta();
    points.push([lon / 1e6, lat / 1e6]);
  }
  return points;
}

export class RouteUnavailable extends Error {}

export async function calculateRoute(endpoint: string, origin: Point, destination: Point, signal: AbortSignal) {
  const response = await fetch(endpoint, {
    method: "POST", redirect: "error", signal, headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ locations: [origin, destination].map(([lon, lat]) => ({ lat, lon })),
      costing: "auto", units: "kilometers", language: "pt-BR", shape_format: "polyline6" }),
  });
  if ([400, 404, 422].includes(response.status)) throw new RouteUnavailable();
  if (!response.ok) throw new Error("Falha no serviço de roteamento");
  try {
    const { trip } = await response.json();
    const leg = trip.legs[0];
    const route: unknown = {
      shape: decodePolyline6(leg.shape), kilometers: trip.summary.length, seconds: trip.summary.time,
      maneuvers: leg.maneuvers.map((step: Record<string, unknown>) => ({
        instruction: step.instruction, start: step.begin_shape_index,
        end: step.end_shape_index, seconds: step.time,
      })),
    };
    if (isRoute(route)) return route;
  } catch { /* Invalid responses are reported separately from connectivity. */ }
  throw new RouteUnavailable();
}

function distance(a: Point, b: Point) {
  const rad = Math.PI / 180;
  const d = Math.sin((b[1] - a[1]) * rad / 2) ** 2 +
    Math.cos(a[1] * rad) * Math.cos(b[1] * rad) * Math.sin((b[0] - a[0]) * rad / 2) ** 2;
  return 12_742_000 * Math.asin(Math.sqrt(Math.min(1, d)));
}

export function simulator(route: Route) {
  const distances = [0];
  for (let i = 1; i < route.shape.length; i++) {
    distances.push(distances[i - 1] + distance(route.shape[i - 1], route.shape[i]));
  }
  const moving = route.maneuvers.filter(step => step.seconds > 0 && step.end > step.start);
  if (!moving.length) moving.push({ ...route.maneuvers[0], start: 0, end: route.shape.length - 1, seconds: route.seconds });
  const total = moving.reduce((sum, step) => sum + step.seconds, 0);
  return (elapsed: number) => {
    const progress = Math.min(1, Math.max(0, elapsed / route.seconds));
    if (progress === 1) return { point: route.shape.at(-1)!, progress, meters: 0, instruction: "Você chegou" };
    let time = total * progress;
    let step = moving[0];
    for (const candidate of moving) {
      step = candidate;
      if (time < step.seconds) break;
      time -= step.seconds;
    }
    const target = distances[step.start] + (distances[step.end] - distances[step.start]) * time / step.seconds;
    let lower = step.start, upper = step.end;
    while (upper - lower > 1) {
      const middle = Math.floor((lower + upper) / 2);
      if (distances[middle] <= target) lower = middle;
      else upper = middle;
    }
    const length = distances[upper] - distances[lower];
    const ratio = length > 0 ? (target - distances[lower]) / length : 0;
    const a = route.shape[lower], b = route.shape[upper];
    const point: Point = [a[0] + (b[0] - a[0]) * ratio, a[1] + (b[1] - a[1]) * ratio];
    const next = route.maneuvers.find(candidate => candidate !== step && candidate.start >= step.end);
    return { point, progress, meters: distances[step.end] - target, instruction: next?.instruction ?? "Chegada ao destino" };
  };
}
