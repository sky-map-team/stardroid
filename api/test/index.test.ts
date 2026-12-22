import { createExecutionContext, waitOnExecutionContext } from "cloudflare:test";
import { env } from "cloudflare:workers";
import { describe, expect, it, vi } from "vitest";
import worker from "../src/index";
import { HOURS, NOW, START, get, outcomes, setUpWorld, totals, upstream, upstreamBody } from "./helpers";

setUpWorld();

const LONDON = "/v1/clouds?lat=51.50&lon=-0.25";

/** An environment whose limiter must not be reached. */
const noLimiter = {
  LIMITER: {
    getByName: () => {
      throw new Error("the limiter was called");
    },
  } as unknown as Env["LIMITER"],
};

describe("answer", () => {
  it("has the documented shape", async () => {
    const cover = Array(HOURS).fill(40);
    cover.splice(0, 4, 0, 100, null, 12.6);
    upstream.mockResolvedValue(Response.json(upstreamBody(cover)));

    const response = await get(LONDON);
    expect(response.status).toBe(200);
    expect(response.headers.get("Content-Type")).toBe("application/json");
    expect(await response.json()).toEqual({
      start: START,
      cover: [0, 100, null, 13, ...Array(HOURS - 4).fill(40)],
      fetched: NOW / 1000,
      credit: { text: "Weather data by Open-Meteo.com", url: "https://open-meteo.com/" },
    });
  });

  it("asks upstream for fixed parameters and forwards nothing from the client", async () => {
    await get("/v1/clouds?lon=-0.250&lat=51.5", {
      headers: { "User-Agent": "client", Cookie: "a=b", "X-Forwarded-For": "192.0.2.1" },
    });
    expect(upstream).toHaveBeenCalledTimes(1);
    const [url, init] = upstream.mock.calls[0]!;
    expect(url).toBe(
      "https://api.open-meteo.com/v1/forecast?latitude=51.50&longitude=-0.25" +
        "&hourly=cloud_cover&past_days=1&forecast_days=3&timeformat=unixtime",
    );
    expect(init.headers).toEqual({ "User-Agent": "SkyMap-api/1.0 (+https://getskymap.app)" });
    expect(init.redirect).toBe("manual");
  });

  it("has no CORS headers and may not be stored, whatever the outcome", async () => {
    const origin = { headers: { Origin: "https://example.com" } };
    const responses = [await get(LONDON, origin), await get(LONDON, origin), await get("/", origin)];
    upstream.mockRejectedValue(new Error("down"));
    responses.push(await get("/v1/clouds?lat=0&lon=0", origin));
    expect(responses.map((r) => r.status)).toEqual([200, 200, 404, 502]);
    for (const { headers } of responses) {
      expect([...headers.keys()].filter((h) => h.startsWith("access-control-"))).toEqual([]);
      expect(headers.get("Cache-Control")).toBe("no-store");
    }
  });
});

describe("an app that hangs up", () => {
  it("leaves the whole request, its total included, to waitUntil", async () => {
    const ctx = createExecutionContext();
    const waitUntil = vi.spyOn(ctx, "waitUntil");
    const request = new Request<unknown, IncomingRequestCfProperties>(`https://api.getskymap.app${LONDON}`);
    void worker.fetch(request, { ...env, TOTALS: totals }, ctx);
    await waitUntil.mock.calls[0]![0];
    expect(outcomes).toEqual(["upstream_ok"]);
    await waitOnExecutionContext(ctx);
  });
});

describe("validation", () => {
  it.each([
    "",
    "?lat=51.5",
    "?lon=0",
    "?lat=51.5&lat=51.5",
    "?lat=51.5&lon=0&lon=0",
    "?lat=51.5&lon=0&hourly=rain",
    "?lat=51.5&lng=0",
    "?LAT=51.5&lon=0",
    "?lat=&lon=0",
    "?lat=abc&lon=0",
    "?lat=NaN&lon=0",
    "?lat=Infinity&lon=0",
    "?lat=5e1&lon=0",
    "?lat=0x10&lon=0",
    "?lat=%2B51.5&lon=0",
    "?lat=%2051.5&lon=0",
    "?lat=51.5%0A&lon=0",
    "?lat=51.&lon=0",
    "?lat=.5&lon=0",
    "?lat=51.5%26past_days%3D9&lon=0",
    "?lat=90.25&lon=0",
    "?lat=-90.25&lon=0",
    "?lat=0&lon=180.25",
    "?lat=0&lon=-180.25",
    "?lat=51.51&lon=0",
    "?lat=51.5&lon=0.1",
  ])("400 for '%s'", async (query) => {
    expect((await get(`/v1/clouds${query}`, undefined, noLimiter)).status).toBe(400);
    expect(upstream).not.toHaveBeenCalled();
    expect(outcomes).toEqual(["rejected"]);
  });

  it.each(["?lat=90&lon=180", "?lat=-90&lon=-180", "?lat=-0&lon=0.75"])("200 for '%s'", async (query) => {
    expect((await get(`/v1/clouds${query}`)).status).toBe(200);
  });

  it.each(["/", "/v1", "/v1/clouds/", "/v2/clouds", "/v1/Clouds"])("404 for %s", async (path) => {
    expect((await get(`${path}?lat=51.5&lon=0`, undefined, noLimiter)).status).toBe(404);
    expect(upstream).not.toHaveBeenCalled();
  });

  it.each(["HEAD", "POST", "PUT", "DELETE", "OPTIONS"])("405 for %s", async (method) => {
    const response = await get(LONDON, { method }, noLimiter);
    expect(response.status).toBe(405);
    expect(response.headers.get("Allow")).toBe("GET");
    expect(upstream).not.toHaveBeenCalled();
  });
});

describe("cache", () => {
  it("answers a repeat without upstream or the limiter, however the cell is spelled", async () => {
    const first = await get("/v1/clouds?lat=51.5&lon=-0.25");
    const second = await get("/v1/clouds?lon=-0.250&lat=51.50", undefined, noLimiter);
    expect(second.status).toBe(200);
    expect(await second.text()).toBe(await first.text());
    expect(upstream).toHaveBeenCalledTimes(1);
    expect(outcomes).toEqual(["upstream_ok", "cache_hit"]);
  });

  it("treats -0 and 0 as one cell", async () => {
    await get("/v1/clouds?lat=-0&lon=0");
    expect((await get("/v1/clouds?lat=0&lon=-0.00", undefined, noLimiter)).status).toBe(200);
  });

  it("keeps cells apart", async () => {
    await get(LONDON);
    await get("/v1/clouds?lat=51.50&lon=0.25");
    expect(upstream).toHaveBeenCalledTimes(2);
  });

  it("stores for three hours", async () => {
    const put = vi.spyOn(caches.default, "put");
    await get(LONDON);
    expect(put.mock.calls[0]![1].headers.get("Cache-Control")).toBe("public, max-age=10800");
  });

  it("never stores an error", async () => {
    const put = vi.spyOn(caches.default, "put");
    upstream.mockRejectedValueOnce(new Error("down"));
    expect((await get(LONDON)).status).toBe(502);
    expect(put).not.toHaveBeenCalled();
    expect((await get(LONDON)).status).toBe(200);
  });
});

describe("upstream failure", () => {
  const good = upstreamBody();
  const shifted = (seconds: number) => ({
    hourly: { ...good.hourly, time: good.hourly.time.map((t) => t + seconds) },
  });
  it.each([
    ["not JSON", () => new Response("<html>")],
    ["null", () => Response.json(null)],
    ["an error object", () => Response.json({ error: true, reason: "no" })],
    ["no cloud cover", () => Response.json({ hourly: { time: good.hourly.time } })],
    ["empty arrays", () => Response.json({ hourly: { time: [], cloud_cover: [] } })],
    ["arrays of different lengths", () => Response.json(upstreamBody([1, 2, 3]))],
    ["cover over 100", () => Response.json(upstreamBody(Array(HOURS).fill(101)))],
    ["negative cover", () => Response.json(upstreamBody(Array(HOURS).fill(-1)))],
    ["cover as text", () => Response.json(upstreamBody(Array(HOURS).fill("40")))],
    [
      "times as text",
      () => Response.json({ hourly: { ...good.hourly, time: Array(HOURS).fill("2026-12-22T00:00") } }),
    ],
    ["hours not starting on the hour", () => Response.json(shifted(1800))],
    ["hours starting at 0", () => Response.json(shifted(-START))],
    [
      "a gap in the hours",
      () => {
        const time = good.hourly.time.map((t, i) => (i > 50 ? t + 3600 : t));
        return Response.json({ hourly: { ...good.hourly, time } });
      },
    ],
    ["a server error", () => new Response("", { status: 503 })],
    ["a redirect", () => new Response(null, { status: 302, headers: { Location: "https://example.com" } })],
  ])("502 for %s, and nothing cached", async (_, respond) => {
    upstream.mockResolvedValueOnce(respond());
    expect((await get(LONDON)).status).toBe(502);
    expect(outcomes).toEqual(["upstream_failed"]);
    expect((await get(LONDON)).status).toBe(200);
    expect(upstream).toHaveBeenCalledTimes(2);
  });

  it("gives up after a timeout", async () => {
    const timeout = vi.spyOn(AbortSignal, "timeout").mockReturnValue(AbortSignal.abort());
    upstream.mockImplementation(async (_, init) => {
      init.signal!.throwIfAborted();
      return Response.json(upstreamBody());
    });
    expect((await get(LONDON)).status).toBe(502);
    expect(timeout).toHaveBeenCalledWith(4_000);
  });

  it("still answers when the report is lost", async () => {
    const report = vi.fn(() => Promise.reject(new Error("unreachable")));
    const LIMITER = {
      getByName: () => ({ acquire: async () => ({ allowed: true, lease: "a" }), report }),
    } as unknown as Env["LIMITER"];
    expect((await get(LONDON, undefined, { LIMITER })).status).toBe(200);
    expect(report).toHaveBeenCalledWith("a", "ok");
    expect(outcomes).toEqual(["upstream_ok"]);
  });

  it("still answers when the cache can't be written", async () => {
    const put = vi.spyOn(caches.default, "put").mockRejectedValue(new Error("full"));
    expect((await get(LONDON)).status).toBe(200);
    expect(put).toHaveBeenCalledTimes(1);
    expect(outcomes).toEqual(["upstream_ok"]);
  });

  it("calls nobody when the limiter can't be reached", async () => {
    const LIMITER = {
      getByName: () => ({ acquire: () => Promise.reject(new Error("over quota")) }),
    } as unknown as Env["LIMITER"];
    const response = await get(LONDON, undefined, { LIMITER });
    expect(response.status).toBe(503);
    expect(response.headers.get("Retry-After")).toBe("300");
    expect(upstream).not.toHaveBeenCalled();
  });
});

describe("privacy", () => {
  it("logs nothing, even on failure", async () => {
    const methods = ["log", "info", "warn", "error", "debug"] as const;
    const spies = methods.map((m) => vi.spyOn(console, m));
    await get(LONDON);
    upstream.mockRejectedValueOnce(new Error("down"));
    await get("/v1/clouds?lat=0&lon=0");
    const broken = await get("/v1/clouds?lat=1&lon=1", undefined, noLimiter);
    expect(broken.status).toBe(500);
    expect(await broken.json()).toEqual({ error: "Internal error" });
    expect(outcomes).toEqual(["upstream_ok", "upstream_failed", "internal_error"]);
    for (const spy of spies) expect(spy).not.toHaveBeenCalled();
  });

  it("the real totals binding accepts a data point", async () => {
    expect((await get(LONDON, undefined, { TOTALS: env.TOTALS })).status).toBe(200);
  });
});

it("an unmocked request is stopped by the network block", async () => {
  vi.unstubAllGlobals();
  const result = await fetch("https://example.com/").then(
    async (r) => `${r.status} ${await r.text()}`,
    (e: unknown) => String(e),
  );
  expect(result).toContain("Tests must not use the network");
  expect(result).not.toMatch(/^200/);
});
