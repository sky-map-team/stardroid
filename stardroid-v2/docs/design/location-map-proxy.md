# Detailed Design: Location Map through Our Proxy

**Status: PROPOSED**, nothing built. Decision numbers are unassigned.

The location sheet's map is the app's only use of Geoapify. Each app calls it directly, and on
busy days that goes over the daily credit limit. This serves coarse maps from `api.getskymap.app`,
shared between users, and has the app place the pin itself.

## 1. The problem

December 2026, from Geoapify's dashboard: 115,851 credits against a limit of 3,000 a day. Quiet
days used about 2,500. Dec 13–14 and every day from Dec 23 were over, peaking near 6,600, in step
with our daily active users.

A direct request costs 1 credit, plus ¼ a tile, plus 1 a marker
([static maps API](https://apidocs.geoapify.com/docs/maps/static/)), about 3 in all. Each device
already caches its own image for as long as Coil or the URL cache keeps it, so more rounding in
the app alone would save little. The cache has to be shared.

## 2. Goals and non-goals

Goals:
- One Geoapify call for each map square, however many users are in it.
- A hard cap on what we ask of Geoapify.
- The pin stays as accurate as now, using only what is on the device.
- No Geoapify key in new app versions.

Non-goals:
- A map that pans or zooms.
- Fixing versions already shipped. They keep calling Geoapify until people update.
- v1.

## 3. The request

`GET /v1/map?lat=51.5&lon=-0.1`

- Both on a **0.1° grid** (about 11 km north to south), rounded by the app before sending.
  `lat` in -85..85, `lon` in -180..179.9, with 180 sent as -180. Anything else is a 400.
- The answer is the image only. Zoom, style and size are fixed in the Worker, so nobody can use
  the endpoint as a general map service. A change to any of them is a new path (`/v2/map`),
  because the app's arithmetic depends on them.
- Provisional: **zoom 10, 640×640 px, no marker, no tilt**, `osm-bright` as now.

## 4. Placing the pin

The app knows the exact position and the square it asked for, so it can find the position in the
image with Web Mercator:

```
world = tileSize * 2^zoom
x(lon) = world * (lon + 180) / 360
y(lat) = world * (1 - asinh(tan(lat)) / π) / 2
offset = (x(lon) - x(squareLon), y(lat) - y(squareLat))      // image px from the center
```

The image is larger than the view, so the app **shifts the image to put the user at the center**
and draws the pin there. It looks as it does now. The shift stops at the image's edge; then the
pin moves off center instead.

With 512 px tiles, the largest shift at zoom 10 is 73 px east–west and `73 / cos(lat)` px
north–south (146 at 60°).

- `tileSize` for Geoapify's zoom levels is **not verified**. Before building, fetch one image with
  markers at known positions and check the formula against it. The zoom and size follow from that.
- The formula is pure Kotlin in `shared/`, with tests at high latitudes and across ±180°.
- Tilt is dropped: a tilted view needs a perspective projection to place the pin.
- The shift can crop the credit Geoapify prints in the image, so the app draws "Powered by
  Geoapify · © OpenStreetMap contributors" itself.
- Night mode tints the pin and credit along with the map.

## 5. The Worker

A second route in `api/`, following the cloud forecast's ([cloud-forecast.md](cloud-forecast.md)
§4): validate, look in the cache, take a permit, call the provider, store, answer.

**Storage: R2**, with the Cache API in front. Geoapify says
[storing static maps is allowed](https://www.geoapify.com/static-maps-api/), with credit.

| | Cache API alone | Workers KV | **R2** |
|---|---|---|---|
| Shared between | one data center | all | all |
| Free-plan writes | no documented limit | 1,000 a day | 1M a month |

Each miss costs credits, so per-data-center caching would waste the most. R2's free tier has
10 GB, but enabling it needs a payment method on the account. Objects expire after 90 days, which
bounds storage and lets maps pick up OpenStreetMap changes.

**Cap.** The existing `UpstreamLimiter` Durable Object, as a separate instance with its own
limits, set below the Geoapify daily limit less what old versions still use. Over the cap: 503.

**Key.** A new Geoapify key, stored as a Worker secret. The old one stays until shipped versions
no longer matter.

**Failure.** The app shows "map unavailable", as now. It never falls back to Geoapify, which
would send every install there during an outage.

**Logging stays off**, and totals gain map outcomes, which give the hit rate.

## 6. What it saves

Unknown until measured. In the 30 days to Dec 31, v1's 2,948 map loads came from 1,319 users in
837 cities, so even that small sample would have shared about a third of first loads. Full volume
should share more. City is only a rough stand-in for a 0.1° square.

A miss at 640×640 with no marker should cost about 3 credits, about the same as now, so the saving
is the hit rate. If it is too low, try a 0.25° grid at zoom 9.

## 7. Privacy

Geoapify would see Cloudflare's address and a square about 11 km a side, not the user's address
and a point to about 100 m. We would receive that square, where today we run no server for maps.
In the same change as the app: `PRIVACY_POLICY.md` (which says we run no such server), the in-app
terms, `TERMS.md`, the iOS privacy manifest and both stores' privacy answers.

## 8. Build order

1. Check the projection (§4) and measure an image's size and credit cost.
2. The Worker route and its tests, deployed and unused.
3. The app on Android and iOS: projection, image, pin, credit, privacy changes; remove the key
   from the build.
4. After release, watch the hit rate and credits.

## 9. Open questions

- Does Geoapify allow serving its images through a proxy? Storing is allowed; we found nothing
  official on proxying. Ask them.
- Does the free plan stop requests over the daily limit, or only warn?
- How long will versions that call Geoapify directly keep the total over the limit?
