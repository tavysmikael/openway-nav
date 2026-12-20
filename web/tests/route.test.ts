import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { test } from "node:test";
import { decodePolyline6, readPlan, simulator, type Point, type Route } from "../src/route.ts";

const scenario = Object.fromEntries(readFileSync(
  new URL("../../tests/fixtures/simulation.properties", import.meta.url), "utf8",
).trim().split("\n").map(line => line.split("=")));
const shape = scenario.shape.split(";").map(pair => pair.split(",").map(Number) as Point);
const route: Route = {
  shape, kilometers: 2, seconds: Number(scenario.totalSeconds),
  maneuvers: [
    { instruction: "Siga em frente", start: 0, end: 1, seconds: 10 },
    { instruction: scenario.nextInstruction, start: 1, end: 2, seconds: 20 },
    { instruction: "Seu destino está à frente", start: 2, end: 2, seconds: 0 },
  ],
};

test("matches the Android scenario for progress and arrival", () => {
  const sample = simulator(route);
  const halfway = sample(Number(scenario.halfwaySeconds));
  assert.ok(Math.abs(halfway.point[0] - Number(scenario.halfwayLongitude)) < 1e-6);
  assert.equal(halfway.instruction, scenario.nextInstruction);
  assert.ok(halfway.meters >= Number(scenario.minMeters) && halfway.meters <= Number(scenario.maxMeters));
  const arrival = sample(route.seconds);
  assert.deepEqual(arrival.point, shape.at(-1));
  assert.equal(arrival.progress, 1);
});

test("decodes polyline6 and rejects truncated coordinates", () => {
  assert.deepEqual(decodePolyline6("??@A??"), [[0, 0], [0.000001, -0.000001], [0.000001, -0.000001]]);
  assert.throws(() => decodePolyline6("??_"));
});

test("restores a versioned saved route but rejects corrupted storage", () => {
  const plan = { origin: shape[0], destination: shape[2], route };
  assert.deepEqual(readPlan(JSON.stringify({ version: 1, ...plan })), plan);
  assert.equal(readPlan(JSON.stringify({ version: 2, ...plan })), null);
  assert.equal(readPlan(JSON.stringify({ version: 1, ...plan, route: { ...route, seconds: 0 } })), null);
});
