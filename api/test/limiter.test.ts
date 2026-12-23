import { evictDurableObject } from "cloudflare:test";
import { describe, expect, it } from "vitest";
import { CAPS, LEASE_SECONDS, MAX_IN_FLIGHT, type LimiterState, type Permit } from "../src/limiter";
import {
  NOW,
  advanceSeconds,
  cell,
  get,
  limiter,
  outcomes,
  seedLimiter,
  setUpWorld,
  upstream,
  upstreamBody,
} from "./helpers";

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
    leases: [],
    consecutiveFailures: 0,
    openUntil: 0,
  };
}

/** Fewer than MAX_IN_FLIGHT, so that it is the cap that refuses. */
const LEFT = 3;
const cases = [
  { name: "day", state: used(DAY.max - LEFT, 0, 0), wait: 13 * 3600 + 39 * 60 + 30 },
  { name: "hour", state: used(HOUR.max - LEFT, HOUR.max - LEFT, 0), wait: 39 * 60 + 30 },
  { name: "minute", state: used(MINUTE.max - LEFT, MINUTE.max - LEFT, MINUTE.max - LEFT), wait: 30 },
];

async function lease(): Promise<string> {
  const permit: Permit = await limiter().acquire();
  if (!permit.allowed) throw new Error(`refused: ${permit.reason}`);
  return permit.lease;
}

function leases(): Promise<string[]> {
  return Promise.all(Array.from({ length: MAX_IN_FLIGHT }, lease));
}

const BUSY = { allowed: false, reason: "busy", retryAfter: 5 };

describe("calls in flight", () => {
  it("are at most four; the rest are refused without opening the circuit", async () => {
    let finish!: () => void;
    const finished = new Promise<void>((resolve) => (finish = resolve));
    // Holds the allowed calls until all 30 requests have either called upstream or been answered.
    // Counting both means that a wrong number of refusals fails below instead of hanging here.
    const finishWhenSettled = () => {
      if (upstream.mock.calls.length + outcomes.length === 30) finish();
    };
    upstream.mockImplementation(async () => {
      finishWhenSettled();
      await finished;
      return Response.json(upstreamBody());
    });
    const pending = Array.from({ length: 30 }, (_, i) =>
      get(cell(i)).then((response) => {
        finishWhenSettled();
        return response;
      }),
    );
    const responses = await Promise.all(pending);

    expect(upstream).toHaveBeenCalledTimes(4);
    expect(responses.filter((r) => r.status === 200)).toHaveLength(4);
    const refused = responses.filter((r) => r.status === 503);
    expect(refused).toHaveLength(26);
    for (const r of refused) expect(r.headers.get("Retry-After")).toBe("5");
    expect(outcomes.slice(0, 26)).toEqual(Array(26).fill("busy"));

    expect((await get(cell(30))).status).toBe(200);
  });

  it.each(["ok", "failed"] as const)("are released by a report of '%s'", async (result) => {
    const [first] = await leases();
    expect(await limiter().acquire()).toEqual(BUSY);
    await limiter().report(first!, result);
    await lease();
    expect(await limiter().acquire()).toEqual(BUSY);
  });

  it("a refusal is not counted as a call", async () => {
    await seedLimiter(used(DAY.max - MAX_IN_FLIGHT - 1, 0, 0));
    const [first] = await leases();
    for (let i = 0; i < 3; i++) expect(await limiter().acquire()).toEqual(BUSY);
    await limiter().report(first!, "ok");
    await lease();
    expect(await limiter().acquire()).toMatchObject({ reason: "capped" });
  });

  it("a lost report frees its place when the lease expires", async () => {
    await leases();
    advanceSeconds(LEASE_SECONDS - 1);
    expect(await limiter().acquire()).toEqual(BUSY);
    advanceSeconds(1);
    await lease();
  });

  it("a late report does not release another call's lease", async () => {
    const [late] = await leases();
    advanceSeconds(LEASE_SECONDS);
    await leases();
    await limiter().report(late!, "ok");
    expect(await limiter().acquire()).toEqual(BUSY);
  });

  it("a repeated report does not release another call's lease", async () => {
    const [first] = await leases();
    await limiter().report(first!, "ok");
    await limiter().report(first!, "ok");
    await lease();
    expect(await limiter().acquire()).toEqual(BUSY);
  });
});

describe("caps", () => {
  it("has the agreed limits", () => {
    expect(CAPS).toEqual([
      { seconds: 86_400, max: 9_000 },
      { seconds: 3_600, max: 4_500 },
      { seconds: 60, max: 300 },
    ]);
  });

  it.each(cases)("concurrent misses never exceed the $name cap", async ({ state, wait }) => {
    await seedLimiter(state);
    const responses = await Promise.all(Array.from({ length: 30 }, (_, i) => get(cell(i))));

    expect(upstream).toHaveBeenCalledTimes(LEFT);
    expect(responses.filter((r) => r.status === 200)).toHaveLength(LEFT);
    const refused = responses.filter((r) => r.status === 503);
    expect(refused).toHaveLength(30 - LEFT);
    for (const r of refused) expect(r.headers.get("Retry-After")).toBe(String(wait));
    expect(outcomes.filter((o) => o === "capped")).toHaveLength(30 - LEFT);
  });

  it.each(cases)("the $name cap lifts when its window ends, not before", async ({ state, wait }) => {
    await seedLimiter(state);
    await Promise.all(Array.from({ length: LEFT }, (_, i) => get(cell(i))));

    advanceSeconds(wait - 1);
    // Later windows of the shorter caps are empty by now, so only this cap can refuse.
    expect(await limiter().acquire()).toEqual({ allowed: false, reason: "capped", retryAfter: 1 });
    advanceSeconds(1);
    expect(await limiter().acquire()).toMatchObject({ allowed: true });
  });

  it("counts from zero to the minute cap", async () => {
    for (let i = 0; i < MINUTE.max; i++) await limiter().report(await lease(), "ok");
    expect(await limiter().acquire()).toMatchObject({ allowed: false, reason: "capped" });
  });

  it("keeps its counts when the object is evicted", async () => {
    await seedLimiter(used(DAY.max - 1, 0, 0));
    expect(await limiter().acquire()).toMatchObject({ allowed: true });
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
    const [first, second] = [await lease(), await lease()];
    await limiter().report(first, "rate_limited");
    await limiter().report(second, "ok");
    expect(await limiter().acquire()).toMatchObject({ allowed: false, reason: "circuit_open" });
  });
});
