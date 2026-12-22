import { useEffect, useRef, useState } from "react";
import * as maplibre from "maplibre-gl";
import type { GeoJSONSource, StyleSpecification } from "maplibre-gl";
import type { FeatureCollection, Point as GeometryPoint } from "geojson";
import type { Point, Route } from "./route";
import "maplibre-gl/dist/maplibre-gl.css";
import workerUrl from "maplibre-gl/dist/maplibre-gl-worker.mjs?url";

maplibre.setWorkerUrl(workerUrl);

const blank: StyleSpecification = { version: 8, sources: {}, layers: [
  { id: "base", type: "background", paint: { "background-color": "#c8dcda" } },
] };
const empty: FeatureCollection = { type: "FeatureCollection", features: [] };

function drawLayers(map: maplibre.Map) {
  map.addSource("route", { type: "geojson", data: empty });
  map.addSource("markers", { type: "geojson", data: empty });
  map.addSource("simulation", { type: "geojson", data: empty });
  map.addLayer({ id: "route-outline", source: "route", type: "line", layout: { "line-cap": "round", "line-join": "round" },
    paint: { "line-color": "#ffffff", "line-width": 10 } });
  map.addLayer({ id: "route-line", source: "route", type: "line", layout: { "line-cap": "round", "line-join": "round" },
    paint: { "line-color": "#087c84", "line-width": 6 } });
  map.addLayer({ id: "points", source: "markers", type: "circle", paint: {
    "circle-radius": 8, "circle-color": ["get", "color"], "circle-stroke-color": "#fff", "circle-stroke-width": 3,
  } });
  map.addLayer({ id: "simulation-dot", source: "simulation", type: "circle", paint: {
    "circle-radius": 10, "circle-color": "#087c84", "circle-stroke-color": "#fff", "circle-stroke-width": 3,
  } });
}

function markers(points: { point: Point | null; color: string }[]): FeatureCollection<GeometryPoint> {
  return { type: "FeatureCollection", features: points.flatMap(({ point, color }) =>
    point ? [{ type: "Feature", geometry: { type: "Point", coordinates: point }, properties: { color } }] : []) };
}

type Props = {
  origin: Point | null; destination: Point | null; route: Route | null; position: Point | null;
  canSelect: boolean; online: boolean; select: (point: Point) => void;
};

export function MapPanel(props: Props) {
  const container = useRef<HTMLDivElement>(null);
  const mapRef = useRef<maplibre.Map | null>(null);
  const latest = useRef(props);
  latest.current = props;
  const [styleRevision, setStyleRevision] = useState(0);
  const [base, setBase] = useState<"loading" | "ready" | "unavailable">("loading");
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!container.current) return;
    let map: maplibre.Map;
    try {
      map = new maplibre.Map({ container: container.current, style: blank, center: [-46.6333, -23.5505],
        zoom: 13, maxZoom: 19, maxTileCacheSize: 100, renderWorldCopies: false, dragRotate: false,
        canvasContextAttributes: { powerPreference: "default" } });
    } catch {
      setFailed(true);
      return;
    }
    mapRef.current = map;
    map.addControl(new maplibre.NavigationControl({ showCompass: false }), "top-right");
    map.getCanvas().setAttribute("aria-label", "Mapa: use as setas para mover e Enter para marcar o centro");
    map.on("click", ({ lngLat }) => {
      if (latest.current.canSelect) latest.current.select(lngLat.wrap().toArray());
    });
    const key = (event: KeyboardEvent) => {
      if (event.key !== "Enter" || !latest.current.canSelect) return;
      event.preventDefault();
      latest.current.select(map.getCenter().wrap().toArray());
    };
    map.getCanvas().addEventListener("keydown", key);
    map.on("style.load", () => {
      drawLayers(map);
      setStyleRevision(value => value + 1);
    });
    const resize = new ResizeObserver(() => map.resize());
    resize.observe(container.current);
    return () => {
      resize.disconnect();
      map.getCanvas().removeEventListener("keydown", key);
      mapRef.current = null;
      map.remove();
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    if (!props.online) {
      map.setStyle(blank, { diff: false });
      setBase("unavailable");
      return;
    }
    const controller = new AbortController();
    setBase("loading");
    fetch("https://tiles.openfreemap.org/styles/liberty", {
      signal: AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]),
    }).then(response => {
      if (!response.ok) throw new Error("Mapa indisponível");
      return response.json() as Promise<StyleSpecification>;
    }).then(style => {
      if (controller.signal.aborted) return;
      map.setStyle(style, { diff: false });
      setBase("ready");
    }).catch(() => {
      if (!controller.signal.aborted) setBase("unavailable");
    });
    return () => controller.abort();
  }, [props.online]);

  useEffect(() => {
    const map = mapRef.current;
    const source = map?.getSource<GeoJSONSource>("route");
    if (!map || !source) return;
    const route = props.route;
    source.setData(route ? { type: "Feature", properties: {}, geometry: { type: "LineString", coordinates: route.shape } } : empty);
    if (route) {
      const bounds = new maplibre.LngLatBounds();
      route.shape.forEach(point => bounds.extend(point));
      map.fitBounds(bounds, { padding: 55, maxZoom: 17, duration: 0 });
    }
  }, [props.route, styleRevision]);

  useEffect(() => {
    mapRef.current?.getSource<GeoJSONSource>("markers")?.setData(markers([
      { point: props.origin, color: "#167c83" }, { point: props.destination, color: "#c45136" },
    ]));
  }, [props.origin, props.destination, styleRevision]);

  useEffect(() => {
    mapRef.current?.getSource<GeoJSONSource>("simulation")?.setData(markers([{ point: props.position, color: "#087c84" }]));
  }, [props.position, styleRevision]);

  return <section className="map-panel" aria-label="Mapa do trajeto">
    <div className="map" ref={container} />
    <div className="crosshair" aria-hidden="true">+</div>
    {props.canSelect && !failed && <button className="map-center" type="button" onClick={() => {
      const center = mapRef.current?.getCenter();
      if (center) props.select(center.wrap().toArray());
    }}>Marcar centro do mapa</button>}
    {(base !== "ready" || failed) && <div className="map-notice" role="status">
      {failed ? "Mapa interativo indisponível neste navegador." :
        base === "loading" ? "Carregando mapa…" : "Mapa-base indisponível. O traçado salvo pode ser exibido."}
    </div>}
    <div className="map-credit"><a href="https://www.openstreetmap.org/copyright">© OpenStreetMap</a> · <a href="https://openfreemap.org/">OpenFreeMap</a></div>
  </section>;
}
