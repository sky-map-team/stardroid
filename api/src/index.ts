import { CIRCUIT_OPEN_SECONDS, type UpstreamResult } from "./limiter";

export { UpstreamLimiter } from "./limiter";

// Never log here: the URL holds the user's grid cell. See README.md, "Logging must stay off".

const CACHE_SECONDS = 3 * 60 * 60;
/** Under the app's own 5 s limit, so that it hears about the failure. */
const UPSTREAM_TIMEOUT_MS = 4_000;
const LIMITER_DOWN_RETRY_SECONDS = 5 * 60;
const USER_AGENT = "SkyMap-api/1.0 (+https://getskymap.app)";
const CREDIT = { text: "Weather data by Open-Meteo.com", url: "https://open-meteo.com/" };

const HOUR_SECONDS = 60 * 60;
/** past_days=1 plus forecast_days=3. */
const EXPECTED_HOURS = 4 * 24;

interface Forecast {
  /** First hour, epoch seconds UTC. */
  start: number;
  /** Total cloud cover in percent, one per hour; null where the provider has no value. */
  cover: (number | null)[];
  /** Epoch seconds UTC. */
  fetched: number;
  credit: { text: string; url: string };
}

interface Cell {
  lat: number;
  lon: number;
}

/** What a request came to: the only thing recorded about it. README.md lists the meanings. */
type Outcome =
  | "rejected"
  | "cache_hit"
  | "upstream_ok"
  | "upstream_failed"
  | "upstream_rate_limited"
  | "capped"
  | "circuit_open"
  | "internal_error";

interface Answer {
  outcome: Outcome;
  response: Response;
}

export default {
  async fetch(request, env, ctx): Promise<Response> {
    let answer: Answer;
    try {
      answer = await handle(request, env, ctx);
    } catch {
      // Swallowed on purpose: an uncaught exception is reported together with its request.
      answer = { outcome: "internal_error", response: failure(500, "Internal error") };
    }
    env.TOTALS.writeDataPoint({ blobs: [answer.outcome] });
    return answer.response;
  },
} satisfies ExportedHandler<Env>;

async function handle(request: Request, env: Env, ctx: ExecutionContext): Promise<Answer> {
  const url = new URL(request.url);
  if (url.pathname !== "/v1/clouds") return rejected(404, "Not found");
  if (request.method !== "GET") return rejected(405, "Method not allowed", { Allow: "GET" });
  const cell = parseCell(url.searchParams);
  if (!cell) return rejected(400, "Expected only lat and lon, on a 0.25 degree grid");

  const key = cacheKey(cell);
  const cached = await caches.default.match(key);
  if (cached) return { outcome: "cache_hit", response: success(await cached.text()) };

  // Finishes even if the app hangs up, so that the call is reported and its answer cached.
  const work = fetchAndCache(cell, key, env);
  ctx.waitUntil(work.catch(() => {}));
  return work;
}

async function fetchAndCache(cell: Cell, key: string, env: Env): Promise<Answer> {
  const limiter = env.LIMITER.getByName("open-meteo");
  let permit;
  try {
    permit = await limiter.acquire();
  } catch {
    // Without a count there is no cap, so don't call upstream.
    return {
      outcome: "internal_error",
      response: unavailable(LIMITER_DOWN_RETRY_SECONDS),
    };
  }
  if (!permit.allowed) {
    return { outcome: permit.reason, response: unavailable(permit.retryAfter) };
  }

  const forecast = await fetchForecast(cell);
  const result: UpstreamResult = typeof forecast === "string" ? forecast : "ok";
  try {
    await limiter.report(result);
  } catch {
    // The call is already counted, and its answer is still good.
  }
  if (forecast === "rate_limited") {
    return { outcome: "upstream_rate_limited", response: unavailable(CIRCUIT_OPEN_SECONDS) };
  }
  if (forecast === "failed") {
    return { outcome: "upstream_failed", response: failure(502, "Forecast provider failed") };
  }

  const body = JSON.stringify(forecast);
  try {
    await caches.default.put(
      key,
      new Response(body, { headers: { "Cache-Control": `public, max-age=${CACHE_SECONDS}` } }),
    );
  } catch {
    // Uncached is still an answer.
  }
  return { outcome: "upstream_ok", response: success(body) };
}

function parseCell(params: URLSearchParams): Cell | null {
  if (params.size !== 2) return null;
  const lat = parseGridCoordinate(params.get("lat"), 90);
  const lon = parseGridCoordinate(params.get("lon"), 180);
  return lat === null || lon === null ? null : { lat, lon };
}

function parseGridCoordinate(text: string | null, limit: number): number | null {
  if (text === null || !/^-?\d+(\.\d+)?$/.test(text)) return null;
  const value = Number(text);
  return Math.abs(value) <= limit && Number.isInteger(value * 4) ? value : null;
}

/** One key per cell, however the request spelled its numbers. */
function cacheKey({ lat, lon }: Cell): string {
  return `https://api.getskymap.app/v1/clouds?lat=${lat.toFixed(2)}&lon=${lon.toFixed(2)}`;
}

async function fetchForecast({ lat, lon }: Cell): Promise<Forecast | "failed" | "rate_limited"> {
  const url =
    `https://api.open-meteo.com/v1/forecast?latitude=${lat.toFixed(2)}&longitude=${lon.toFixed(2)}` +
    "&hourly=cloud_cover&past_days=1&forecast_days=3&timeformat=unixtime";
  try {
    const response = await fetch(url, {
      headers: { "User-Agent": USER_AGENT },
      redirect: "manual",
      signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
    });
    if (response.status !== 200) {
      await response.body?.cancel();
      return response.status === 429 ? "rate_limited" : "failed";
    }
    return parseForecast(await response.json()) ?? "failed";
  } catch {
    return "failed";
  }
}

function parseForecast(body: unknown): Forecast | null {
  const hourly = (body as { hourly?: { time?: unknown; cloud_cover?: unknown } } | null)?.hourly;
  const time = hourly?.time;
  const cover = hourly?.cloud_cover;
  if (!Array.isArray(time) || !Array.isArray(cover)) return null;
  if (time.length !== EXPECTED_HOURS || cover.length !== EXPECTED_HOURS) return null;

  const start: unknown = time[0];
  if (typeof start !== "number" || start <= 0 || !Number.isInteger(start / HOUR_SECONDS)) return null;
  if (!time.every((t, i) => t === start + i * HOUR_SECONDS)) return null;
  if (!cover.every(isCover)) return null;

  return {
    start,
    cover: cover.map((c) => (c === null ? null : Math.round(c))),
    fetched: Math.floor(Date.now() / 1000),
    credit: CREDIT,
  };
}

function isCover(value: unknown): value is number | null {
  return value === null || (typeof value === "number" && value >= 0 && value <= 100);
}

function success(body: string): Response {
  return json(200, body);
}

function rejected(status: number, message: string, headers?: Record<string, string>): Answer {
  return { outcome: "rejected", response: failure(status, message, headers) };
}

function unavailable(retryAfter: number): Response {
  return failure(503, "Forecast unavailable, try later", { "Retry-After": String(retryAfter) });
}

function failure(status: number, error: string, headers?: Record<string, string>): Response {
  return json(status, JSON.stringify({ error }), headers);
}

/** no-store: the app keeps its own copy, and nothing between should keep a URL with a cell. */
function json(status: number, body: string, headers: Record<string, string> = {}): Response {
  return new Response(body, {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store", ...headers },
  });
}
