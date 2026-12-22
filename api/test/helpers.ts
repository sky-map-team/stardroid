import { createExecutionContext, reset, runInDurableObject, waitOnExecutionContext } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { afterEach, beforeEach, vi } from "vitest";
import worker from "../src/index";
import type { LimiterState } from "../src/limiter";

export const HOURS = 96;
/** 10:20:30 UTC, so 30 s are left in the minute and 39.5 minutes in the hour. */
export const NOW = Date.UTC(2026, 11, 22, 10, 20, 30);
export const START = Date.UTC(2026, 11, 21) / 1000;

export const upstream = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();
export const outcomes: string[] = [];

/** Fresh storage and cache, a fixed clock and a working upstream for every test. */
export function setUpWorld(): void {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"], now: NOW });
    upstream.mockReset().mockImplementation(async () => Response.json(upstreamBody()));
    vi.stubGlobal("fetch", upstream);
    outcomes.length = 0;
  });
  afterEach(async () => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    vi.useRealTimers();
    await reset();
  });
}

export function upstreamBody(cover: unknown[] = Array(HOURS).fill(40)) {
  return {
    latitude: 51.495842,
    longitude: -0.24719238,
    hourly_units: { time: "unixtime", cloud_cover: "%" },
    hourly: {
      time: Array.from({ length: HOURS }, (_, i) => START + i * 3600),
      cloud_cover: cover,
    },
  };
}

export async function get(
  pathAndQuery: string,
  init?: RequestInit<IncomingRequestCfProperties>,
  overrides: Partial<Env> = {},
): Promise<Response> {
  const ctx = createExecutionContext();
  const totals = {
    writeDataPoint(point?: AnalyticsEngineDataPoint) {
      const label = point?.blobs?.[0];
      // A second field would be something recorded about the request.
      if (Object.keys(point ?? {}).join() !== "blobs" || point?.blobs?.length !== 1) {
        throw new Error("A data point must hold only an outcome label");
      }
      outcomes.push(String(label));
    },
  };
  const request = new Request<unknown, IncomingRequestCfProperties>(
    `https://api.getskymap.app${pathAndQuery}`,
    init,
  );
  const response = await worker.fetch(request, { ...env, TOTALS: totals, ...overrides }, ctx);
  await waitOnExecutionContext(ctx);
  return response;
}

/** The nth of many different cells, so that each request is a cache miss. */
export function cell(n: number): string {
  const lat = (n % 300) * 0.25 - 37.5;
  const lon = Math.floor(n / 300) * 0.25;
  return `/v1/clouds?lat=${lat}&lon=${lon}`;
}

export function limiter() {
  return env.LIMITER.getByName("open-meteo");
}

export async function seedLimiter(state: LimiterState): Promise<void> {
  await runInDurableObject(limiter(), (_, ctx) => ctx.storage.kv.put("state", state));
}

export function advanceSeconds(seconds: number): void {
  vi.setSystemTime(Date.now() + seconds * 1000);
}
