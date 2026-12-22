# api.getskymap.app

A Cloudflare Worker that gives the app hourly cloud cover from Open-Meteo, with a cache and a hard
cap on upstream calls. Design: section 4 of
[`cloud-forecast.md`](../stardroid-v2/docs/design/cloud-forecast.md). It is separate from the
website's Worker (`web/`) so that a bad deploy of one can't break the other.

- `npm ci`, then `npm test` and `npm run check` (generates the binding types, then type checks)
- `npm run dev` runs it locally. That calls the real Open-Meteo; the tests can't.
- `src/index.ts`: validation, cache, upstream call. `src/limiter.ts`: the Durable Object that holds
  the caps and the circuit.

## Request and response

`GET /v1/clouds?lat=51.50&lon=-0.25`

Both parameters are required, on a 0.25° grid, with `lat` in -90..90 and `lon` in -180..180.
Nothing else is accepted.

```json
{
  "start": 1798070400,
  "cover": [12, 8, null],
  "fetched": 1798113600,
  "credit": { "text": "Weather data by Open-Meteo.com", "url": "https://open-meteo.com/" }
}
```

- `start`: the first hour, epoch seconds UTC. It is 00:00 UTC yesterday when `fetched`.
- `cover`: total cloud cover, one entry per hour for 96 hours: a whole number from 0 to 100, or
  `null` where the provider has no value.
- `fetched`: when we got it from the provider, epoch seconds UTC.
- `credit`: must be shown, linked, beside the data.

New fields may be added within `v1`; clients must ignore ones they don't know.

| Status | When |
|---|---|
| 400 | Missing, repeated, extra, malformed, out-of-range or off-grid parameter |
| 404 / 405 | Any other path / any method but GET |
| 502 | The provider failed, timed out (4 s) or sent something unexpected |
| 503 | Over a cap, calls stopped, or the limiter is unreachable. `Retry-After` is in seconds |

Errors are `{"error": "..."}`. Responses are `Cache-Control: no-store`, because the app keeps its own
copy, and have no CORS headers, so other sites' pages can't read them.

## Limits

- An answer is cached for 3 hours per cell, in each Cloudflare data center.
- Upstream calls: at most 9,000 per UTC day, 4,500 per clock hour and 500 per clock minute.
- A 429 from the provider, or 5 failures in a row, stops all upstream calls for an hour.

## Setting it up on Cloudflare

1. **Workers & Pages > Create > import this repository.** Name `skymap-api` (it must match
   `wrangler.jsonc`), root directory `api`, production branch `master`, no build command, deploy
   command `npx wrangler deploy`.
2. **Turn off preview deployments:** Settings > Build > Branch control, untick preview builds.
   Otherwise every branch pushed to the repository starts a build.
3. **Add the hostname by hand:** Settings > Domains & Routes > Add > Custom domain,
   `api.getskymap.app`. It is deliberately not in `wrangler.jsonc`. `workers.dev` is off there, so
   the Worker is unreachable until this is done.
4. **Check logging is off,** as below.
5. **Check caching on the custom domain.** The Cache API does nothing on `workers.dev`. Request the
   same cell twice within a few minutes: `fetched` must be the same both times. (A different value
   can also mean the two requests reached different data centers, so try a few times.)

   ```
   curl 'https://api.getskymap.app/v1/clouds?lat=51.50&lon=-0.25'
   ```

## Logging must stay off

The URL holds the user's grid cell, and Cloudflare's request logs would put it next to an IP address.
The app's privacy policy says we keep no record of who asked. So:

- `wrangler.jsonc` turns off observability, invocation logs, traces and Logpush. Keep them there: a
  deploy overrides the dashboard. New Workers have logs on by default.
- After the first deploy, and after changing settings, check the dashboard as well:
  - **the Worker:** Settings > Observability shows logs and traces off, with no Tail Worker;
  - **the `getskymap.app` zone:** no Logpush job covers HTTP requests.
- Don't leave `wrangler tail` or the dashboard's live logs running: they show full URLs.
- Never log URLs, cells or IP addresses in the code, or put them in a data point.

## Totals

Each request writes one data point to the Workers Analytics Engine dataset `skymap_api_totals`,
holding only an outcome label:

| Label | Meaning | Upstream call? |
|---|---|---|
| `cache_hit` | Answered from the cache | no |
| `upstream_ok` | Answered by the provider | yes |
| `upstream_failed` | Provider error, timeout or unexpected body | yes |
| `upstream_rate_limited` | Provider answered 429 | yes |
| `capped` | Refused, over one of our caps | no |
| `circuit_open` | Refused, calls are stopped for an hour | no |
| `rejected` | 400, 404 or 405 | no |
| `internal_error` | Our bug, or the limiter is unreachable | usually not |

Read them with the SQL API, using an API token with the *Account Analytics: Read* permission. Data is
kept for three months. Multiply by `_sample_interval`, as rows may be sampled:

```
curl "https://api.cloudflare.com/client/v4/accounts/$ACCOUNT_ID/analytics_engine/sql" \
  -H "Authorization: Bearer $API_TOKEN" \
  -d "SELECT toStartOfInterval(timestamp, INTERVAL '1' DAY) AS day, blob1 AS outcome,
        SUM(_sample_interval) AS requests
      FROM skymap_api_totals
      WHERE timestamp > NOW() - INTERVAL '7' DAY
      GROUP BY day, outcome ORDER BY day, outcome"
```

Compare the three upstream labels, added together, with the 9,000 a day cap.
