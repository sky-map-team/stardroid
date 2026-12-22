import { DurableObject } from "cloudflare:workers";

const MINUTE = 60;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

// Below Open-Meteo's free limits of 600 a minute, 5,000 an hour and 10,000 a day. Longest first,
// so that a refusal reports the longest wait. Windows are aligned to the UTC clock.
export const CAPS = [
  { seconds: DAY, max: 9_000 },
  { seconds: HOUR, max: 4_500 },
  { seconds: MINUTE, max: 500 },
] as const;

export const MAX_CONSECUTIVE_FAILURES = 5;
export const CIRCUIT_OPEN_SECONDS = HOUR;

export type Permit =
  | { allowed: true }
  | { allowed: false; reason: "capped" | "circuit_open"; retryAfter: number };

export type UpstreamResult = "ok" | "failed" | "rate_limited";

export interface LimiterState {
  /** One per entry in CAPS; `window` is the number of whole windows since the epoch. */
  counts: { window: number; calls: number }[];
  consecutiveFailures: number;
  /** Epoch seconds; upstream calls are refused before this. */
  openUntil: number;
}

/**
 * Counts upstream calls and refuses them over a cap or while the circuit is open. There is one
 * instance worldwide. Its methods never await, so concurrent requests can't interleave in them.
 */
export class UpstreamLimiter extends DurableObject<Env> {
  /** Call before each upstream request; an allowed call is counted whether or not it succeeds. */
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

    for (const count of counts) count.calls++;
    this.save({ ...state, counts });
    return { allowed: true };
  }

  report(result: UpstreamResult): void {
    const state = this.load();
    if (result === "ok") {
      // Skips the write in the usual case, to save the free plan's row writes.
      if (state.consecutiveFailures > 0) this.save({ ...state, consecutiveFailures: 0 });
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
        consecutiveFailures: 0,
        openUntil: 0,
      }
    );
  }

  private save(state: LimiterState): void {
    this.ctx.storage.kv.put("state", state);
  }
}
