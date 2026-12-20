import { expect, test } from "@playwright/test";

function polyline(points: number[][]) {
  let lastLat = 0, lastLon = 0;
  function encode(delta: number) {
    let encoded = "", value = delta < 0 ? -delta * 2 - 1 : delta * 2;
    while (value >= 32) {
      encoded += String.fromCharCode((value % 32) + 95);
      value = Math.floor(value / 32);
    }
    return encoded + String.fromCharCode(value + 63);
  }
  return points.map(([lat, lon]) => {
    const y = Math.round(lat * 1e6), x = Math.round(lon * 1e6);
    const encoded = encode(y - lastLat) + encode(x - lastLon);
    lastLat = y;
    lastLon = x;
    return encoded;
  }).join("");
}

test("selects points by keyboard, retries Valhalla, and reopens a saved plan offline", async ({ page, context }) => {
  const pageErrors: string[] = [];
  page.on("pageerror", error => pageErrors.push(error.message));
  await page.route("https://tiles.openfreemap.org/styles/liberty", route => route.abort());
  let attempts = 0;
  await page.route("**/valhalla/route", async request => {
    if (++attempts === 1) {
      await request.fulfill({ status: 503 });
      return;
    }
    const { locations } = request.request().postDataJSON();
    const shape = polyline(locations.map(({ lat, lon }: { lat: number; lon: number }) => [lat, lon]));
    await request.fulfill({ json: { trip: {
      summary: { length: 1.5, time: 100 },
      legs: [{ shape, maneuvers: [
        { instruction: "Siga em frente", begin_shape_index: 0, end_shape_index: 1, time: 100 },
        { instruction: "Chegada", begin_shape_index: 1, end_shape_index: 1, time: 0 },
      ] }],
    } } });
  });
  await page.goto("/");
  await expect(page.getByText("Posição Galileo indisponível")).toBeVisible();
  const map = page.locator("canvas.maplibregl-canvas");
  await map.focus();
  await page.keyboard.press("Enter");
  await page.keyboard.press("ArrowRight");
  await page.waitForTimeout(500);
  await page.keyboard.press("Enter");
  await page.getByRole("button", { name: "Calcular rota" }).click();
  await expect(page.getByRole("alert")).toContainText("Erro de conexão");
  await page.getByRole("button", { name: "Tentar novamente" }).click();
  await expect(page.getByText("1,5 km")).toBeVisible();
  await page.getByRole("button", { name: "Salvar rota" }).click();
  await expect(page.getByText("Rota salva neste navegador.")).toBeVisible();

  await page.waitForFunction(() => !!navigator.serviceWorker.controller);
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByText("Sem conexão")).toBeVisible();
  await expect(page.getByText("Mapa-base offline")).toBeVisible();
  await expect(page.getByRole("button", { name: "Calcular rota" })).toBeDisabled();
  await page.getByRole("button", { name: "Abrir rota salva" }).click();
  await expect(page.getByText("1,5 km")).toBeVisible();
  await page.getByRole("button", { name: "Iniciar simulação" }).click();
  await page.getByRole("button", { name: "Pausar" }).click();
  const progress = page.getByRole("progressbar");
  const pausedValue = await progress.getAttribute("value");
  await page.waitForTimeout(350);
  await expect(progress).toHaveAttribute("value", pausedValue!);
  await page.getByRole("button", { name: "Retomar" }).click();
  await expect(page.getByText("Você chegou")).toBeVisible({ timeout: 13000 });
  await page.getByRole("button", { name: "Encerrar" }).click();
  await expect(page.getByText("Posição Galileo indisponível")).toBeVisible();
  expect(attempts).toBe(2);
  expect(pageErrors).toEqual([]);
});

test("selects both points by touch on a narrow viewport", async ({ browser }) => {
  const context = await browser.newContext({ hasTouch: true, isMobile: true, viewport: { width: 390, height: 844 } });
  try {
    const page = await context.newPage();
    await page.route("https://tiles.openfreemap.org/styles/liberty", route => route.abort());
    await page.goto("/");
    const map = page.locator("canvas.maplibregl-canvas");
    await map.tap({ position: { x: 110, y: 205 } });
    await map.tap({ position: { x: 240, y: 275 } });
    await expect(page.getByRole("button", { name: "Calcular rota" })).toBeEnabled();
  } finally {
    await context.close();
  }
});
