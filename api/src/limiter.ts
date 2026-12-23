import { DurableObject } from "cloudflare:workers";

const MINUTE = 60;
export const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

// Below Open-Meteo's free limits of 600 a minute, 5,000 an hour and 10,000 a day. It counts hours and
// days by the clock, as we do, but starts a client's minute at any second, so the minute cap is half
// the limit: two adjacent windows of ours total at most 600.
// Longest first, so that a refusal reports the longest wait.
export const CAPS = [
  { seconds: DAY, max: 9_000 },
  { seconds: HOUR, max: 4_500 },
  { seconds: MINUTE, max: 300 },
] as const;

export const MAX_CONSECUTIVE_FAILURES = 5;
export const CIRCUIT_OPEN_SECONDS = HOUR;

// Open-Meteo allows a free client 1 running call and 5 in total, and sees this Worker as one client.
// A sixth would get a 429, which stops all calls for an hour.
export const MAX_IN_FLIGHT = 4;
/** Under the app's own 5 s limit, so that it hears about the failure. */
export const UPSTREAM_TIMEOUT_SECONDS = 4;
/** The extra 2 s covers the round trips to and from this object, before and after the call. */
export const LEASE_SECONDS = UPSTREAM_TIMEOUT_SECONDS + 2;
export const BUSY_RETRY_SECONDS = 5;

export type Permit =
  | { allowed: true; lease: string }
  | { allowed: false; reason: "capped" | "circuit_open" | "busy"; retryAfter: number };

export type UpstreamResult = "ok" | "failed" | "rate_limited";

export interface LimiterState {
  /** One per entry in CAPS; `window` is the number of whole windows since the epoch. */
  counts: { window: number; calls: number }[];
  /** Calls in flight; `expires` is in epoch seconds. */
  leases: { id: string; expires: number }[];
  consecutiveFailures: number;
  /** Epoch seconds; upstream calls are refused before this. */
  openUntil: number;
}

/**
 * Counts upstream calls and refuses them over a cap or while the circuit is open. There is one
 * instance worldwide. Its methods never await, so concurrent requests can't interleave in them.
 */
export class UpstreamLimiter extends DurableObject<Env> {
  /**
   * Call before each upstream request, and pass the lease to `report` after it. An allowed call is
   * counted whether or not it succeeds.
   */
  acquire(): Permit {
    const now = Date.now() / 1000;
    const state = this.load();
    if (now < state.openUntil) {
      return { allowed: false, reason: "circuit_open", retryAfter: Math.ceil(state.openUntil - now) };
    }

    const counts = CAPS.map(({ seconds }, i) => {
      const window = Math.floor(now / seconds);
      const previous = state.counts[i];
      return { window, calls: previous?.window === window ? previous.calls : 0 };
    });
    for (const [i, { seconds, max }] of CAPS.entries()) {
      const { window, calls } = counts[i]!;
      if (calls >= max) {
        const retryAfter = Math.ceil((window + 1) * seconds - now);
        return { allowed: false, reason: "capped", retryAfter };
      }
    }

    const leases = state.leases.filter(({ expires }) => expires > now);
    if (leases.length >= MAX_IN_FLIGHT) {
      return { allowed: false, reason: "busy", retryAfter: BUSY_RETRY_SECONDS };
    }

    const lease = crypto.randomUUID();
    for (const count of counts) count.calls++;
    this.save({ ...state, counts, leases: [...leases, { id: lease, expires: now + LEASE_SECONDS }] });
    return { allowed: true, lease };
  }

  /**
   * Releases only the lease it is given. A repeated report finds none; a late one may still find its
   * own expired lease, which is harmless.
   */
  report(lease: string, result: UpstreamResult): void {
    const loaded = this.load();
    const state = { ...loaded, leases: loaded.leases.filter(({ id }) => id !== lease) };
    if (result === "ok") {
      this.save({ ...state, consecutiveFailures: 0 });
      return;
    }
    const consecutiveFailures = state.consecutiveFailures + 1;
    if (result === "rate_limited" || consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
      const openUntil = Date.now() / 1000 + CIRCUIT_OPEN_SECONDS;
      this.save({ ...state, consecutiveFailures: 0, openUntil });
    } else {
      this.save({ ...state, consecutiveFailures });
    }
  }

  private load(): LimiterState {
    return (
      this.ctx.storage.kv.get<LimiterState>("state") ?? {
        counts: [],
        leases: [],
        consecutiveFailures: 0,
        openUntil: 0,
      }
    );
  }

  private save(state: LimiterState): void {
    this.ctx.storage.kv.put("state", state);
  }
}
