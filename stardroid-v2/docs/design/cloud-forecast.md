# Detailed Design: Cloud Forecast on the Tonight Sheet

**Status: BUILT, flag off** on Android and iOS. The proxy (§4) is built, in `api/`, but not deployed,
and rollout (§11, step 5) has not started. Decision numbers are unassigned.

**Release:** the code merges when it is ready and ships with the flag off in whichever release is
next. Turning the flag on is a separate decision (§11, step 5).

The Tonight sheet says what is up tonight but not whether you will be able to see it. This adds
the hourly cloud cover to the sheet's night timeline, from Open-Meteo, through a small caching
proxy that we run. From the ideas list in #1468.

## 1. Goals and non-goals

Goals:
- Show, for tonight only, when the sky is likely to be clear.
- Put a hard ceiling on what we ask of the weather provider, however many people install the app.
- Be able to stop the traffic or change provider without an app release.
- Send no more about the user than the forecast needs.

Non-goals:
- A weather app: no temperature, rain, wind, or days beyond tonight.
- Seeing and transparency. A different kind of forecast, for a smaller audience.
- Changing the highlights or tonight's pick because of cloud. The forecast sits beside them.
- F-Droid. It never gets this feature (§6).
- Widgets, the digest and the share card (§9).

## 2. What the user sees

- **A cloud lane** in the timeline card (`TimelineCard`), under the sky band and on the same time
  axis: one cell per hour, more opaque with more cloud. It uses theme colors, so night mode
  tints it like the rest. A "Clouds" label sits above the cells, styled and placed like the other
  rows' labels, at the start of the window. It isn't read out: the sentence already says it.
- **One sentence** under the card, about the dark part of the night (`darkStart` to `darkEnd` in
  `NightWindow`, or the whole window if it never gets dark). It is also added to the timeline's
  content description, so nothing depends on seeing the shading. It describes only what is left of
  the night: dark hours that have ended don't count, and one in progress does, so "starts the night"
  means starting with the first hour still counted. Once dark has begun, "all night" reads "for the
  rest of the night". The lane still covers the whole night. After dark ends there is no sentence,
  and so no lane or credit either, and no offer or request.
- **The credit**, "Weather data by Open-Meteo.com", linked, next to the sentence. The provider
  requires a link beside the data.

An hour is *clear* below 30% cover, *cloudy* above 70% and *partly cloudy* between. The first row
that matches gives the sentence:

| Dark hours | Sentence |
|---|---|
| All clear | Mostly clear all night |
| All cloudy | Cloudy all night |
| Longest clear run is 2 h or more and starts the night | Mostly clear until 1:00 |
| Longest clear run is 2 h or more and ends the night | Clearing after 1:00 |
| Longest clear run is 2 h or more, in the middle | Clearest from 23:00 to 2:00 |
| Half the hours or more are cloudy | Mostly cloudy tonight |
| Anything else | Partly cloudy tonight |

The thresholds are a starting point, to be checked against real nights before rollout.

How hours are counted (`cloudNight`):
- Entry `i` of the forecast covers `[start + i h, start + (i + 1) h)`. It counts as dark when its
  midpoint is inside the dark span, start included and end excluded.
- A clear run starts or ends the night when it includes the first or last counted hour. Of equally
  long runs, the earliest is used.
- There is no sentence if any counted hour has no value, or if the dark span is too short to hold
  an hour's midpoint. The lane and credit are then dropped too, as after dark ends: a forecast shows
  all three or nothing.
- The lane's cells are clipped to the window. Under a midnight sun there are no cells and no
  sentence.

**The offer.** The forecast is opt-in (§6). Until the user has been asked, a row under the timeline
takes the place of the lane: "Cloud forecast", "See when the sky may be clear tonight". It needs the
flag on and a timeline to put the forecast on, and requests nothing. Tapping it opens the first-use
dialog, which says that the forecast needs the approximate location, rounded to about 28 km (17
miles) and sent to Sky Map's server; that it comes from Open-Meteo; and that it can be turned off in
Settings.

- *Turn on* saves the agreement, then loads the forecast into the open sheet.
- *Not now* saves off. The offer doesn't come back; Settings can still turn the forecast on.
- Dismissing the dialog saves nothing, so the offer stays. If an answer can't be saved, the offer
  comes back.

Settings shows the same dialog (`CloudForecastDialog`) before turning the forecast on.

**Loading and failure.** The sheet never waits for the forecast. A cached forecast is drawn with the
sheet; otherwise the labelled lane is held empty while the request runs (as `pickPending` does for
the pick) and the request gives up after 5 s. A clear hour is drawn faintly, so that a clear night
doesn't look like an empty lane. With no forecast, the lane, sentence and credit are all absent,
with no error message. Without a location there is no request.

## 3. Provider

**Open-Meteo, free tier.** Terms checked 2026-12-22:

- Free for non-commercial use. Apps without subscriptions or advertising are given as an example,
  and tip jars are explicitly allowed. The definition follows Creative Commons, which says it
  "turns on the use, not the identity of the reuser", so being published by an LLC is not itself
  a problem. **Adding ads or a subscription to Sky Map would end this**, and mean a paid plan.
- Fewer than 10,000 calls a day, 5,000 an hour and 600 a minute. They can block applications that
  misuse the service without notice.
- The data is CC BY 4.0, with the link described in §2.
- Their server logs may hold coordinates for up to 90 days.

No permission is needed. We should still send a short courtesy note before a wide rollout, saying
who we are and what traffic to expect: November's CelesTrak overload (#1269) is the reason.

**Backup: MET Norway** (`api.met.no`). Free for commercial use too, worldwide, with hourly cloud
cover for the first days. Limited to 20 requests a second across all installs, and its terms
prefer that mobile apps go through a proxy. We move to it if Open-Meteo declines, blocks us or is
outgrown. Its quota differs, but nothing in the app does.

## 4. The proxy

A Cloudflare Worker at `https://api.getskymap.app`, in a new top-level `api/` directory. It is
separate from the website's Worker (`web/`) so that a bad deploy of one can't break the other.

### Why have one

Not chiefly for volume. In early December 3.4% of Android daily users and about 5% on iOS opened
Tonight from the menu (tonight-sheet-redesign.md §1). At our busiest recent day, 82,000 users, 5%
is about 4,100 opens. Widget and notification opens come on top and are not yet measured; even if
they doubled it, that is 8,200, before any caching. What the proxy gives us is:

- **A hard cap.** Apps calling directly can't know what the others have used.
- **Control over versions already shipped.** Provider, parameters and caching change on our side.
- **Privacy.** The provider sees Cloudflare's address and a coarse grid cell, not the user's IP.

### Request and response

`GET /v1/clouds?lat=51.50&lon=-0.25`

The app rounds the location to a **0.25° grid** (at most about 28 km a side) *before* sending it.
Cloud forecasts are not reliable at a finer scale, and neighbors then share a cached answer. The
proxy answers 400 to anything out of range, off the grid, or with other parameters.

```json
{
  "start": 1797984000,
  "cover": [12, 8, 35],
  "fetched": 1798113600,
  "credit": { "text": "Weather data by Open-Meteo.com", "url": "https://open-meteo.com/" }
}
```

`start` is the first hour (epoch seconds, UTC), and `cover` is total cloud cover in percent, one
entry per hour, or `null` for an hour the provider has no value for. The proxy asks Open-Meteo for `hourly=cloud_cover`, `past_days=1`,
`forecast_days=3`, `timeformat=unixtime`: the past day is needed because at 2 a.m. "tonight" began
yesterday. That is one call by their counting.

The credit comes from the proxy because it must change with the provider. The app opens the link
only if it is `https`. New fields may be added within `v1`; the app ignores unknown ones.

### Caching and the cap

Each cell's answer is cached for 3 hours. Cloudflare offers two places to keep it:

| | Workers KV | Cache API (**chosen**) |
|---|---|---|
| Shared between | all Cloudflare data centers | users of the same data center |
| Writes on the free plan | 1,000 a day | no daily limit documented |

- **Why not KV.** Every open that finds no fresh forecast for its cell is a write. Users are spread
  around the world, so in the worst case that is every open: about 4,100 on our busiest recent day
  from the menu alone, far over 1,000.
- **What the Cache API costs us.** Two people in one cell who reach different data centers cause
  two upstream calls. That is acceptable: if caching never helped at all, those 4,100 opens would
  still be under the cap below. The cap is the number to watch, not the cache.
- **If it proves too leaky,** the $5 plan includes 1M KV writes a month, about 33,000 a day.

The cap:

- On a cache miss, one Durable Object counts upstream calls **before** they are made: at most
  **9,000 per UTC day, 4,500 per hour and 300 per minute**, counted by the clock hour and minute.
  Over a cap, the proxy answers 503 with `Retry-After` and calls nobody.
- At most **4 calls in flight**: Open-Meteo allows a free client 1 running call and 5 in total, and
  sees the whole proxy as one client. Over that, the answer is a 503 with a short `Retry-After`.
- If Open-Meteo answers 429, or fails 5 times in a row, all upstream calls stop for an hour.

### Keeping others out

The app is open source, so no key or header in it can be secret. Instead:

1. The endpoint does one narrow thing and never forwards URLs or parameters.
2. The cap bounds the harm: the worst an abuser can do is hide the forecast until midnight UTC.
3. No CORS headers, so other websites' pages can't read it.
4. If abuse appears: Firebase App Check (Play Integrity, App Attest). Not at first, as it can lock
   out sideloaded copies and modified phones.

There is no per-IP rate limit at launch (§12). If one is added it must be loose: mobile carriers put
many users behind one address, so a tight one would block real people.

### Logging

The request URL holds the grid cell, so per-request logs must be **off** in the Worker's settings,
and the code must not log URLs, cells or IP addresses. We keep only totals: requests, cache hits,
upstream calls, errors.

The totals go to Workers Analytics Engine: one data point per request, holding only a label for how
the request ended (such as `cache_hit` or `capped`). The free plan allows 100,000 data points a day,
the same as Worker requests. `api/README.md` lists the labels and how to read them.

Our settings don't cover Cloudflare's own analytics for the zone. On the free plan it may keep sampled
request logs for up to 31 days, with the IP address and path, and possibly the query, which holds the
grid cell. The privacy policy must say so.

### Cost

| | Free plan | Paid plan |
|---|---|---|
| Price | $0 | from $5 a month |
| Worker requests | 100,000 a day | 10M a month, then $0.30 per million |
| Durable Object requests | 100,000 a day | |

The free plan is enough. It stops at the limit rather than billing, and the app then simply shows
no forecast.

## 5. In the app

**When it fetches.** Only when the Tonight sheet opens, and only if all of these hold: the
flag is on, the user has turned the forecast on (§6; not asked yet counts as off), the terms are
accepted, there is a location, tonight still has hours to describe (§2), and no usable forecast is
cached. Never from a widget, worker, notification or app start. With the flag or the setting off, a
cached forecast isn't shown either.

Calls for the same cell share one request. It carries on if the sheet closes, so its answer is
cached for the next open.

**Cache.** One forecast, for one cell, in the platform's cache directory so that it is left out of
backups.
- Under 3 hours since download, same cell: used without a request.
- Older: a new request, falling back to the cached one only if that fails and it is under 12 hours
  old by `fetched`. It goes on being used during the wait after a failure.
- A different cell: never used.
- A file that can't be read, or dated in the future, counts as no cache.
- If the file can't be written, the forecast and any wait are kept in memory instead.

**After a failure.** No automatic retry. The next sheet open may try again after 15 minutes, or
after `Retry-After` if the proxy sent one, whether shorter or longer, up to 24 hours; a zero or
negative one is ignored. The wait covers every cell, and another cell's answer never shortens it. It
is saved with the forecast, so a restart doesn't end it unless the file couldn't be written. No
answer in 5 s and an unusable answer are failures too; a closed sheet is not. CelesTrak's days-long
circuit breaker is not needed here, because the proxy is ours and protects the provider itself.

**Where the code goes.**

| Piece | Place |
|---|---|
| `CloudForecast`, parsing, the sentence rule, grid rounding | common code, beside `NightTimeline` |
| `CloudForecastSource` interface, with a `None` | `shared/model` |
| Cache and fetch policy (`CloudForecastRepository`) | `shared/viewmodels`, tested with a fake source and clock |
| Android HTTP client | `app/src/gms` |
| iOS HTTP client | `app-ios` |
| State | `TonightViewModel`, a new constructor parameter, as `passes` and `notices` are |
| Drawing | `TimelineCard` and `TonightContent` in `shared/ui` |

`TonightViewModel` reaches the repository and the setting through `TonightClouds`. `show()` replaces
the state in stages for the share card and the pick, so the clouds are kept in a field of their own
and applied to every state it emits. A result is dropped if its sheet has closed or been replaced.

The sheet always uses the real clock, not the map's, so time travel needs no special case.

## 6. Flag, setting and F-Droid

- **Flag:** `Experiment.CLOUD_FORECAST("cloud_forecast_enabled")`, false in every shipped default.
  `isEnabled` decides whether the lane and setting exist; `isEnabledNow` is checked again just
  before a request. On iOS it is also in the `ServerControlled` set.
- **Setting:** "Cloud forecast", opt-in, shown only when the flag is on. It has three states: not
  asked yet (the default, which counts as off), on and off.
- **First use:** a dialog says what is sent and to whom, and asks. Agreeing is the only way to turn
  the forecast on: `Settings` has `agreeToCloudForecast()` and `declineCloudForecast()`, and no
  plain setter.
- **F-Droid: never.** Three independent things ensure it:
  1. `ExperimentConfig.Static` has the flag off, and nothing can change it remotely.
  2. `FlavorEdges.cloudForecastSource()` returns `CloudForecastSource.None` there.
  3. The Android HTTP client is in the `gms` source set, so it isn't in the F-Droid APK.

  A test in the fdroid source set asserts 1 and 2, so changing a default later can't enable it.

## 7. Privacy

In the same change as the feature, `PRIVACY_POLICY.md` needs:
- The summary's statement that location leaves the device only for the map picture corrected.
- A new section: when the request is made, that it carries a location rounded to about 28 km, that
  it goes to our server on Cloudflare (which sees the IP address), that we don't record who asked,
  that Cloudflare may keep a sample of requests, for up to 31 days, including the IP
  address and the rounded location, that Open-Meteo gets the rounded location only, that nothing is
  sent until the user agrees in the first-use dialog (§6), and how to turn it off again. It also
  lists the failure event and says F-Droid is excluded.

The terms text is updated too, without making anyone accept the terms again: the dialog is where
the user agrees to this.

Also check the terms text (`eula.xml`), `TERMS.md` section 3, `PrivacyInfo.xcprivacy`, and the Play
and App Store answers on approximate location. Those depend on the stores' definitions of
"collected" for data that isn't kept, so read them at the time.

Analytics: one event, `cloud_forecast_failed_ev`, with no parameters. Traffic is measured at the
proxy. The event goes in the policy too.

## 8. Testing

- **Common:** each sentence row and the thresholds; nights spanning midnight, clock changes and
  polar nights; missing hours; grid rounding at the poles and at ±180°; malformed responses.
- **Fetch policy:** one request for repeated opens; none with the flag or setting off; the
  15-minute and `Retry-After` waits; stale fallback; change of cell.
- **View model:** the forecast survives the share-card and pick stages, whichever comes first.
- **Proxy:** validation, a cache hit makes no upstream call, the cap holds under concurrent
  requests, an upstream 429 stops calls.
- **On devices:** night mode, large fonts, airplane mode.

## 9. Later

- **Widget.** It could show a forecast the sheet has already cached, but must not fetch: widgets
  refresh on every install that has one, used or not, which is the pattern behind #1269.
- **Low, middle and high cloud.** Thin high cloud counts as full cover but spoils less.
- **The share card and the digest.**

## 10. Second user of the proxy: CelesTrak

A separate change, after the forecast has proved the setup. Every install needs the same two
records (the ISS and Tiangong), so we would fetch them twice a day for everyone: four requests a
day to CelesTrak in total, however many users there are. Today's fetching has run at 100% without
apparent trouble (#1274), so this is insurance, not a fix.

- **Serve a static file.** Cloudflare doesn't limit or charge for static asset requests. A
  scheduled job fetches both records, checks them, and publishes only if they are good. Through a
  Worker they would share the 100,000 requests a day with the forecast; failed fetches alone
  reached 129,000 on November 12.
- **The app never falls back to CelesTrak**, or an outage of ours would send every install there
  at once. It keeps using its cached elements.
- **Ask CelesTrak first** whether they are happy for us to redistribute the data.
- The usage-policy rules in satellite-tracking.md (the 2-hour minimum, stopping on any non-200)
  move to the job, with an alert to us when it stops.
- Older versions keep calling CelesTrak directly until people update.
- satellite-tracking.md rejects some sources because they would need a server of ours. That
  reasoning needs revisiting in the same change.

## 11. Build order

1. The proxy, with its tests, deployed and unused.
2. Common code: model, sentence, cache and fetch policy.
3. The sheet, setting, Android wiring and F-Droid test, plus the privacy changes. Flag off.
4. iOS wiring.
5. The courtesy note to Open-Meteo, and a check of the App Store privacy answers and the Play Data
   safety form against the forecast request, both before the flag is turned on. Then rollout by
   Remote Config percentage: beta, 10%, 50%, 100%, watching upstream calls against the cap at each
   step.

New strings are left for the release's translation pass.

## 12. Open questions

1. **Does the free Cloudflare plan include the per-IP rate limit we need?** Its documentation
   doesn't say. If not, launch with the cap alone.
2. **How many opens come from widgets and notifications?** `tonight_sheet_opened_ev` will show it
   once Dawn is widely installed. Check before step 5: the estimate in §4 depends on it.

## Decisions

- 2026-12-22: Build order as in §11. The first build covers steps 1 to 4, on Android and iOS;
  CelesTrak (§10), widgets and rollout are not part of it.
- 2026-12-22: The forecast is opt-in, with a dialog on first use that says what is sent. This
  replaces an earlier decision the same day to have it on by default.
- 2026-12-22: The terms text is updated without asking anyone to accept the terms again.
- 2026-12-22: No sentence if any dark hour is missing, and nothing at all under a midnight sun.
- 2026-12-22: A cached forecast 3 to 12 hours old is used only if a new request fails.
- 2026-12-22: App changes merge when ready, flag off, rather than waiting for a release to ship.
- 2026-12-22: The proxy launches without a per-IP limit unless the free plan is shown to have one.
- 2026-12-23: If the first request after *Turn on* fails, the sheet says nothing.
- 2026-12-23: Answering the offer on the sheet is logged like a change of the setting.
- 2026-12-23: The iOS client reads the body through a session delegate, so that it can stop at
  the size cap, and sends `Accept-Language: *` in place of the device's languages.
