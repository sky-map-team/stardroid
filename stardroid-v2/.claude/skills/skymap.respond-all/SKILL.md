---
name: skymap.respond-all
description: Run skymap.respond-reviews then skymap.respond-supporters from one command.
---

# Sky Map — Respond to everything

Runs both response workflows back to back from one command.

1. Invoke the `skymap.respond-reviews` skill (Play Store and App Store reviews) via the Skill tool and follow
   it through to its approval step.
2. Invoke the `skymap.respond-supporters` skill (Buy Me a Coffee) via the Skill tool and follow
   it the same way.

## Rules

- Each skill keeps its own approval gate. **Never post anything without approval**, and approval
  for one set of replies does not cover the other.
- Run the two **sequentially**, not interleaved, so proposals aren't mixed up. Do the fetch for
  both first if you like, but present reviews, then supporters, as separate numbered lists.
- If one source is unavailable (no unanswered reviews, BMAC connector not loaded), say so in
  one line and carry on with the other.
- Finish with a combined summary: replies posted per source, skipped, and failed.
- Pass any user arguments (language, date range, star rating) to whichever skill they apply to.
