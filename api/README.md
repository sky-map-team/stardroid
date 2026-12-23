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
  "start": 1797984000,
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
| 500 | A bug in the Worker |
| 502 | The provider failed, timed out (4 s) or sent something unexpected |
| 503 | Over a cap, 4 calls already in flight, calls stopped, or the limiter is unreachable. `Retry-After` is in seconds |

Errors are `{"error": "..."}`. Responses are `Cache-Control: no-store`, because the app keeps its own
copy, and have no CORS headers, so other sites' pages can't read them.

## Limits

- An answer is cached for 3 hours per cell, in each Cloudflare data center.
- Upstream calls: at most 9,000 per UTC day, 4,500 per clock hour and 300 per clock minute.
- At most 4 upstream calls in flight. Open-Meteo allows a free client 1 running call and 5 in total,
  and sees this Worker as one client. A request over this is refused with a 5 s `Retry-After`.
- A 429 from the provider, or 5 failures in a row, stops all upstream calls for an hour.

## Setting it up on Cloudflare

1. **Workers & Pages > Create > import this repository.** Name `skymap-api` (it must match
   `wrangler.jsonc`), root directory `api`, production branch `master`, build command
   `npm run check && npm test`, so that a failing test stops the deploy, deploy command `npx wrangler deploy`. At
   the first deploy, read the build log to confirm that the tests ran: they need Cloudflare's build
   image to run the Workers runtime. Then, in Settings > Build > Build watch paths, *replace* the
   default include path `*` with `api/*`, so that app changes don't redeploy it. Adding `api/*`
   beside `*` does nothing. Workers Analytics Engine needs no setup according to Cloudflare's
   [guide](https://developers.cloudflare.com/analytics/analytics-engine/get-started/): the dataset is
   created on the first write. If the first deploy still asks for it to be enabled, do that in the
   dashboard and deploy again.
2. **Turn off preview deployments:** Settings > Build > Branch control, untick preview builds.
   Otherwise every branch pushed to the repository starts a build.
3. **Add the hostname by hand:** Settings > Domains & Routes > Add > Custom domain,
   `api.getskymap.app`. It is deliberately not in `wrangler.jsonc`. `workers.dev` is off there, so
   the Worker is unreachable until this is done.
4. **Check logging is off,** as below.
5. **Check caching on the custom domain.** The Cache API does nothing on `workers.dev`. Request the
   same cell twice within a few minutes and compare `fetched`. It matches only when both requests
   reach the same data center (the end of the `CF-Ray` response header names it), so compare two that
   did.

   ```
   curl -i 'https://api.getskymap.app/v1/clouds?lat=51.50&lon=-0.25'
   ```
6. **Check that no client IP reaches the provider.** The code forwards no headers, but Cloudflare adds
   some of its own. Attach a throwaway Worker to a temporary hostname in the same zone, with only this:

   ```js
   export default { fetch: () => fetch("https://httpbin.org/headers?show_env=1") };
   ```

   Keep `show_env=1`: without it httpbin hides the proxy headers, and the check can pass wrongly. Open
   the page and look for your own address, both IPv4 and IPv6. It passes only if neither appears
   anywhere in the output; if one does, don't launch. Then delete the Worker and the hostname.

   Passed on 2026-12-23, on a `getskymap.app` hostname, over IPv4 and IPv6: `X-Forwarded-For` held only
   Cloudflare's own addresses.
7. **See what the zone's analytics show.** After a few requests, open Security > Analytics for the
   `getskymap.app` zone and note whether the query string appears. See "Logging must stay off".
8. **Check that bot protection doesn't block the app.** The app can't solve a challenge. In the
   `getskymap.app` zone, open Security > Settings:
   - [Bot Fight Mode](https://developers.cloudflare.com/bots/get-started/bot-fight-mode/) must be off.
     It covers the whole zone, website included, and no custom rule or Page Rule can skip it for one
     hostname.
   - [Browser Integrity Check](https://developers.cloudflare.com/waf/tools/browser-integrity-check/) is
     on by default and challenges clients with a missing or unusual `User-Agent`. Turn it off for
     `api.getskymap.app` with a Configuration Rule.
   - [Under Attack mode](https://developers.cloudflare.com/fundamentals/reference/under-attack-mode/)
     challenges everyone. If the website ever needs it, turn it on with a Configuration Rule that
     leaves out `api.getskymap.app`.
   - No custom or rate limiting rule may block or challenge `api.getskymap.app`, and AI crawler and
     agent access policies should stay at Allow.

   Then request a forecast with the app's own HTTP clients, from a phone on mobile data, and look in
   Security > Events for anything blocked or challenged.

## Logging must stay off

The URL holds the user's grid cell, and Cloudflare's request logs would put it next to an IP address.
We don't want to keep a record of who asked. So:

- `wrangler.jsonc` turns off observability, invocation logs, traces, Issues and Logpush. Keep
  them there: a deploy overrides the dashboard. New Workers have logs on by default.
- After the first deploy, and after changing settings, check the dashboard as well:
  - **the Worker:** Settings > Observability shows logs, traces and Issues off, with no Tail Worker;
  - **the `getskymap.app` zone:** no Logpush job covers HTTP requests.
- Don't leave `wrangler tail` or the dashboard's live logs running: they show full URLs.
- Never log URLs, cells or IP addresses in the code, or put them in a data point.

**These settings do not cover the zone's own analytics.** Whatever `wrangler.jsonc` says, Cloudflare
keeps sampled request logs for `getskymap.app` hostnames, for up to 31 days on the free plan, and its
dashboards show the IP address and path. On 2026-12-23 the dashboard's request details (Observability >
Logs, `httpRequestsAdaptive`) showed no query string, and so no grid cell. That doesn't prove that
Cloudflare doesn't hold it, so the privacy policy must still allow for this.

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
| `busy` | Refused, 4 calls were already in flight | no |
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
