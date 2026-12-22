import { useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import { createRoot } from "react-dom/client";
import { MapPanel } from "./MapPanel";
import { calculateRoute, readPlan, RouteUnavailable, simulator, type Plan, type Point, type Route } from "./route";
import "./style.css";

const storageKey = "openway-nav:saved-plan";
const endpoint = import.meta.env.VITE_VALHALLA_ROUTE || "/valhalla/route";
const number = new Intl.NumberFormat("pt-BR", { maximumFractionDigits: 1 });

function savedPlan() {
  try { return readPlan(localStorage.getItem(storageKey)); }
  catch { return null; }
}

function coords(point: Point | null) {
  return point ? `${point[1].toFixed(5)}, ${point[0].toFixed(5)}` : "Aguardando seleção";
}

function App() {
  const [origin, setOrigin] = useState<Point | null>(null);
  const [destination, setDestination] = useState<Point | null>(null);
  const [route, setRoute] = useState<Route | null>(null);
  const [saved, setSaved] = useState(savedPlan);
  const [feedback, setFeedback] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [online, setOnline] = useState(navigator.onLine);
  const [phase, setPhase] = useState<"idle" | "running" | "paused" | "arrived">("idle");
  const [elapsed, setElapsed] = useState(0);
  const currentElapsed = useEffectEvent(() => elapsed);
  const request = useRef<AbortController | null>(null);
  const sampleRoute = useMemo(() => route ? simulator(route) : null, [route]);
  const sample = phase !== "idle" ? sampleRoute?.(elapsed) : null;
  const arrived = sample?.progress === 1;
  const livePhase = arrived ? "arrived" : phase;

  useEffect(() => {
    function sync() { setOnline(navigator.onLine); }
    window.addEventListener("online", sync);
    window.addEventListener("offline", sync);
    return () => {
      window.removeEventListener("online", sync);
      window.removeEventListener("offline", sync);
      request.current?.abort();
    };
  }, []);

  useEffect(() => {
    if (phase !== "running" || !route) return;
    const started = performance.now();
    const baseline = currentElapsed();
    const timer = window.setInterval(() => {
      const next = baseline + (performance.now() - started) / 100;
      setElapsed(Math.min(next, route.seconds));
      if (next >= route.seconds) setPhase("arrived");
    }, 100);
    return () => window.clearInterval(timer);
  }, [phase, route]);

  function resetRoute() {
    request.current?.abort();
    setLoading(false);
    setRoute(null);
    setError("");
    setFeedback("");
    setPhase("idle");
    setElapsed(0);
  }

  function select(point: Point) {
    if (phase !== "idle") return;
    resetRoute();
    if (!origin || destination) {
      setOrigin(point);
      setDestination(null);
    } else setDestination(point);
  }

  async function calculate() {
    if (!origin || !destination || !online) return;
    resetRoute();
    const controller = new AbortController();
    request.current = controller;
    setLoading(true);
    try {
      const result = await calculateRoute(endpoint, origin, destination,
        AbortSignal.any([controller.signal, AbortSignal.timeout(20000)]));
      if (!controller.signal.aborted) setRoute(result);
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause instanceof RouteUnavailable
        ? "Rota indisponível. Confira os pontos e tente novamente."
        : "Erro de conexão com o Valhalla. Tente novamente.");
    } finally {
      if (!controller.signal.aborted) setLoading(false);
    }
  }

  function save() {
    if (!origin || !destination || !route) return;
    const plan: Plan = { origin, destination, route };
    try {
      localStorage.setItem(storageKey, JSON.stringify({ version: 1, ...plan }));
      setSaved(plan);
      setFeedback("Rota salva neste navegador.");
    } catch { setFeedback("Não foi possível gravar a rota neste navegador."); }
  }

  function openSaved() {
    if (!saved) return;
    resetRoute();
    setOrigin(saved.origin);
    setDestination(saved.destination);
    setRoute(saved.route);
    setFeedback("Rota salva aberta. Nenhum recálculo foi necessário.");
  }

  function removeSaved() {
    try {
      localStorage.removeItem(storageKey);
      setSaved(null);
      setFeedback("Rota removida deste navegador.");
    } catch { setFeedback("Não foi possível remover a rota."); }
  }

  return <>
    <header className="masthead">
      <div className="brand"><span className="brand-symbol" aria-hidden="true">↗</span> OpenWay <span>Nav</span></div>
      <div className="connection"><span aria-hidden="true" data-online={online} />{online ? "Conectado" : "Sem conexão"}</div>
    </header>
    <main className="workspace">
      <aside className="panel" aria-label="Planejamento e simulação">
        {phase === "idle" ? <>
          <h1>Planejar rota</h1>
          <p className="muted">Marque a origem e o destino no mapa.</p>
          <div className="waypoints">
            <div><i /> <span>Origem<strong>{coords(origin)}</strong></span></div>
            <div><i /> <span>Destino<strong>{coords(destination)}</strong></span></div>
          </div>
          <div className="actions">
            <button className="primary" onClick={calculate} disabled={!destination || loading || !online}>
              {loading ? "Calculando…" : error ? "Tentar novamente" : "Calcular rota"}
            </button>
            <button onClick={() => { resetRoute(); setOrigin(null); setDestination(null); }} disabled={!origin}>Limpar</button>
          </div>
          {error && <p className="error" role="alert">{error}</p>}
          <p className="status" role="status">{loading ? "Consultando o Valhalla." : feedback}</p>
          {route && <section className="route-card" aria-label="Resumo da rota">
            <div className="metrics"><strong>{number.format(route.kilometers)} km</strong><span>{Math.max(1, Math.round(route.seconds / 60))} min estimados</span></div>
            <div className="actions">
              <button className="primary" onClick={() => { setElapsed(0); setPhase("running"); }}>Iniciar simulação</button>
              <button onClick={save}>Salvar rota</button>
            </div>
            <details><summary>Manobras ({route.maneuvers.length})</summary>
              <ol>{route.maneuvers.map((step, index) => <li key={index}>{step.instruction}</li>)}</ol>
            </details>
          </section>}
          <section className="offline" aria-label="Disponibilidade offline">
            <h2>Disponibilidade offline</h2>
            <dl><div><dt>Rota salva</dt><dd>{saved ? "Disponível neste navegador" : "Nenhuma"}</dd></div>
              <div><dt>Mapa-base offline</dt><dd>Indisponível</dd></div>
              <div><dt>Recálculo offline</dt><dd>Indisponível</dd></div></dl>
            {saved && <div className="actions"><button onClick={openSaved}>Abrir rota salva</button><button onClick={removeSaved}>Remover</button></div>}
          </section>
          <p className="position-status">Posição Galileo indisponível</p>
        </> : <>
          <h1>Simulação</h1>
          <p className="simulation-label">Posição simulada · 10×</p>
          <p className="muted">{livePhase === "paused" ? "Simulação pausada" : livePhase === "arrived" ? "Chegada" : "Simulação em andamento"}</p>
          <div className="route-card">
            <h2>{sample?.instruction}</h2>
            {!arrived && <p>{Math.round(sample?.meters ?? 0)} m até a manobra</p>}
            <progress max={1} value={sample?.progress ?? 0} aria-label="Progresso da simulação" />
            <p>{Math.floor((sample?.progress ?? 0) * 100)}% do percurso</p>
          </div>
          <div className="actions">
            {livePhase === "running" && <button className="primary" onClick={() => setPhase("paused")}>Pausar</button>}
            {livePhase === "paused" && <button className="primary" onClick={() => setPhase("running")}>Retomar</button>}
            <button onClick={() => { setPhase("idle"); setElapsed(0); }}>Encerrar</button>
          </div>
        </>}
      </aside>
      <MapPanel origin={origin} destination={destination} route={route} position={sample?.point ?? null}
        online={online} canSelect={phase === "idle"} select={select} />
    </main>
  </>;
}

createRoot(document.getElementById("root")!).render(<App />);
if (import.meta.env.PROD && "serviceWorker" in navigator) {
  navigator.serviceWorker.register(`${import.meta.env.BASE_URL}sw.js`).catch(() => {
    // The planner stays usable if the browser prevents installing the offline shell.
  });
}
