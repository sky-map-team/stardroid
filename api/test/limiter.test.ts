import { evictDurableObject } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { CAPS, type LimiterState } from "../src/limiter";
import { NOW, advanceSeconds, cell, get, limiter, outcomes, seedLimiter, setUpWorld, upstream } from "./helpers";

setUpWorld();

const [DAY, HOUR, MINUTE] = CAPS;

/** State with `calls` already made in the current day, hour and minute. */
function used(day: number, hour: number, minute: number): LimiterState {
  const calls = [day, hour, minute];
  return {
    counts: CAPS.map(({ seconds }, i) => ({
      window: Math.floor(NOW / 1000 / seconds),
      calls: calls[i]!,
    })),
    consecutiveFailures: 0,
    openUntil: 0,
  };
}

const cases = [
  { name: "day", state: used(DAY.max - 5, 0, 0), wait: 13 * 3600 + 39 * 60 + 30 },
  { name: "hour", state: used(HOUR.max - 5, HOUR.max - 5, 0), wait: 39 * 60 + 30 },
  { name: "minute", state: used(MINUTE.max - 5, MINUTE.max - 5, MINUTE.max - 5), wait: 30 },
];

describe("caps", () => {
  it("has the agreed limits", () => {
    expect(CAPS).toEqual([
      { seconds: 86_400, max: 9_000 },
      { seconds: 3_600, max: 4_500 },
      { seconds: 60, max: 500 },
    ]);
  });

  it.each(cases)("concurrent misses never exceed the $name cap", async ({ state, wait }) => {
    await seedLimiter(state);
    const responses = await Promise.all(Array.from({ length: 30 }, (_, i) => get(cell(i))));

    expect(upstream).toHaveBeenCalledTimes(5);
    expect(responses.filter((r) => r.status === 200)).toHaveLength(5);
    const refused = responses.filter((r) => r.status === 503);
    expect(refused).toHaveLength(25);
    for (const r of refused) expect(r.headers.get("Retry-After")).toBe(String(wait));
    expect(outcomes.filter((o) => o === "capped")).toHaveLength(25);
  });

  it.each(cases)("the $name cap lifts when its window ends, not before", async ({ state, wait }) => {
    await seedLimiter(state);
    await Promise.all(Array.from({ length: 5 }, (_, i) => get(cell(i))));

    advanceSeconds(wait - 1);
    // Later windows of the shorter caps are empty by now, so only this cap can refuse.
    expect(await limiter().acquire()).toEqual({ allowed: false, reason: "capped", retryAfter: 1 });
    advanceSeconds(1);
    expect(await limiter().acquire()).toEqual({ allowed: true });
  });

  it("counts from zero to the minute cap", async () => {
    const permits = await Promise.all(
      Array.from({ length: MINUTE.max + 20 }, () => limiter().acquire()),
    );
    expect(permits.filter((p) => p.allowed)).toHaveLength(MINUTE.max);
  });

  it("keeps its counts when the object is evicted", async () => {
    await seedLimiter(used(DAY.max - 1, 0, 0));
    expect(await limiter().acquire()).toEqual({ allowed: true });
    await evictDurableObject(limiter());
    expect(await limiter().acquire()).toMatchObject({ allowed: false, reason: "capped" });
  });

  it("counts failed calls too", async () => {
    await seedLimiter(used(DAY.max - 1, 0, 0));
    upstream.mockRejectedValue(new Error("down"));
    expect((await get(cell(1))).status).toBe(502);
    expect((await get(cell(2))).status).toBe(503);
    expect(upstream).toHaveBeenCalledTimes(1);
  });
});

describe("circuit", () => {
  it("opens for an hour on an upstream 429", async () => {
    upstream.mockResolvedValueOnce(new Response("slow down", { status: 429 }));
    const first = await get(cell(1));
    expect(first.status).toBe(503);
    expect(first.headers.get("Retry-After")).toBe("3600");

    advanceSeconds(3599);
    const second = await get(cell(2));
    expect(second.status).toBe(503);
    expect(second.headers.get("Retry-After")).toBe("1");
    expect(upstream).toHaveBeenCalledTimes(1);

    advanceSeconds(1);
    expect((await get(cell(3))).status).toBe(200);
    expect(outcomes).toEqual(["upstream_rate_limited", "circuit_open", "upstream_ok"]);
  });

  it("opens for an hour after five failures in a row", async () => {
    upstream.mockImplementation(async () => new Response("oops", { status: 500 }));
    for (let i = 0; i < 5; i++) expect((await get(cell(i))).status).toBe(502);

    const stopped = await get(cell(5));
    expect(stopped.status).toBe(503);
    expect(stopped.headers.get("Retry-After")).toBe("3600");
    expect(upstream).toHaveBeenCalledTimes(5);

    advanceSeconds(3600);
    expect((await get(cell(6))).status).toBe(502);
    expect(upstream).toHaveBeenCalledTimes(6);
  });

  it("a success starts the count of failures again", async () => {
    const fail = async () => new Response("oops", { status: 500 });
    for (let round = 0; round < 2; round++) {
      for (let i = 0; i < 4; i++) {
        upstream.mockImplementationOnce(fail);
        expect((await get(cell(round * 10 + i))).status).toBe(502);
      }
      expect((await get(cell(round * 10 + 4))).status).toBe(200);
    }
  });

  it("a late success does not close it", async () => {
    await limiter().report("rate_limited");
    await limiter().report("ok");
    expect(await limiter().acquire()).toMatchObject({ allowed: false, reason: "circuit_open" });
  });
});
