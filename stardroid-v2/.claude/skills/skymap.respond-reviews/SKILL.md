---
name: skymap.respond-reviews
description: Use when asked to respond to, reply to, or draft replies for Google Play Store or Apple App Store reviews for Sky Map. Triggers on "respond to reviews", "reply to reviews", "draft review replies", or any request to handle user feedback from the Play Store or App Store.
---

# Sky Map — Respond to Play Store and App Store Reviews

## Overview

This skill fetches unanswered Google Play and App Store reviews, drafts empathetic replies grounded in the
troubleshooting guide, presents them for approval, then posts the approved replies.

**Never post a reply without explicit user approval.**

Package name: `com.google.android.stardroid` — this is a **single Play Store listing shared by
both `stardroid-v1/` and `stardroid-v2/`** (v2 is designed to ship as an update
to the same listing). Reviews may describe behavior from whichever
build is currently live in production — don't assume from this skill's location that reviews
are about v2 specifically. This is a copy of v1's `skymap.respond-reviews` skill kept in sync in
both module trees since the review stream and troubleshooting docs are shared, not per-module.

App Store: bundle ID `io.penterakt.skymap` (iOS, v2 only). Unless the user names one store, do
both and keep the two lists separate.

**Classic Sky Map** is a second, separate Play listing: `io.penterakt.skymap.classic` (v1 under a
new id, "Eclipse" build, no new features, essential fixes only). **Always fetch and respond to
both Play packages**, with the same filters, and keep the two lists separate (label each
proposal `[Play]` or `[Play Classic]`). `reply_to_review` must get the package the review came
from. If the Classic call returns 403 (the reviews API account has not been granted that app,
or the listing is not published yet), say so in one line and carry on with the main listing.

---

## Step 1 — Fetch reviews

### App Store reviews

Run `python3 -I .claude/skills/skymap.respond-reviews/asc_reviews.py list` (from `stardroid-v2/`;
add `--all` to include answered ones). It uses the same ASC API key as the Fastfile
(`~/.appstoreconnect/private_keys/`, or `APP_STORE_CONNECT_KEY_PATH`) and prints JSON with `id`,
`rating`, `title`, `body`, `reviewer`, `territory` and `date`. There are no server-side filters;
filter client-side. Treat the reviewer's `title` as part of the review. Territory is a 3-letter
country code, not a language, so infer the reply language from the text.

### Google Play reviews

#### Live reviews (default)

Use `mcp__google-play-reviews__list_reviews` with `unansweredOnly: true`.

**Always use server-side filters to avoid fetching huge result sets.** Fetching without filters
can return thousands of reviews and hit token limits.

Apply any filters the user provides:
- **Star rating** — no server-side filter available; fetch with other filters first, then filter client-side by `review.starRating`
- **Keywords / topics** — **always pass as `searchText`** — use the server to narrow results before they reach the client. For multiple topics (e.g. "compass or location"), make two parallel calls with different `searchText` values.
- **Language** — pass as `language` (BCP-47 code)
- **Date range** — pass as `startDate`/`endDate` for historical reviews; filter client-side by `review.lastModified` for live reviews

#### Historical reviews (GCS bucket)

If the user asks for reviews **older than what the Play API returns** (typically ~7 days), or
explicitly references "historical" / "old" reviews, fetch the monthly CSV exports from the Play
Console bucket with `gsutil` (already authenticated on the maintainer's machine):

```bash
BUCKET=gs://pubsite_prod_rev_10977061519360116830/reviews
gsutil ls $BUCKET/                       # one file per month, ..._YYYYMM.csv
mkdir -p /tmp/skymap-reviews
gsutil cp $BUCKET/reviews_com.google.android.stardroid_202610.csv /tmp/skymap-reviews/
```

- **When the user says "download" reviews**, copy the requested month(s) (or all, if asked) into
  `/tmp/skymap-reviews/` and **reply with the downloaded file names/paths** — don't dump contents
  unless asked. Use `gsutil -m cp` with a wildcard for ranges, e.g. `..._2026*.csv`.
- To analyse, `grep`/read the downloaded CSVs to filter by date, keyword, star rating, language.
  Check `file` first — Play exports can be UTF-16; convert with `iconv -f UTF-16 -t UTF-8` if so.
- Columns of interest: `Review Text`, `Star Rating`, `Reviewer Language`, `Developer Reply Text`
  (empty = unanswered) and `Review Link`, whose `reviewId=` query parameter is the ID
  `reply_to_review` needs. Reviewer names are **not** in the CSV, so don't promise to thank by name.
- Classic's exports use the same bucket with the Classic package id in the file name
  (`reviews_io.penterakt.skymap.classic_YYYYMM.csv`); check with `gsutil ls` first.
- This replaces the MCP `list_historical_reviews` and the old local
  `~/Code/production/stardroidreviews/` copy.

**Caveat:** Each CSV is a snapshot refreshed by Play (the current month changes). Reply status
reflects the export time, so some "unanswered" results may already have replies. Treat results as
candidates and note this limitation to the user.

---

## Step 2 — Classify each review

For each review, classify the issue before drafting. Use the most specific matching class —
the sub-classes below have different response framing.

| Class | Signals |
|---|---|
| **compass-inaccurate** | "wrong direction", "points wrong way", "inaccurate", "off by X degrees", "compass" |
| **compass-calibrated-still-wrong** | "I calibrated it but it's still wrong/inaccurate", "figure-8 doesn't help", "calibrated 50 times" |
| **compass-broke-after-update** | "worked before the update", "broke after update", "used to work fine", "last update ruined it" |
| **map-frozen** | "doesn't move", "stuck", "frozen", "won't track" |
| **jitter** | "jittery", "shaky", "jumpy", "wobbles", "stutters", "jerky" |
| **location** | "wrong location", "wrong city", "Polaris near horizon", "latitude", "permission" |
| **time/timezone** | "wrong time", "time zone", "off by hours", "clock" |
| **wants-old-look** | dislikes the v2 look or clutter, "worked better before", "liked the old version", asks for the old app back |
| **very-negative** | 1–2 stars with no specific technical complaint, "useless", "garbage" |
| **positive** | 4–5 stars with no complaint |
| **other** | anything else |

---

## Step 3 — Draft the reply

Read `@../troubleshooting-llm.md` before drafting any complaint reply — it contains response
framing, ordered steps, and phrases to avoid for each complaint class. Also read
`@../troubleshooting.md` for the full technical detail. You only need to read these if there are
complaints or issues — not needed for purely positive reviews. Both files live at the repo root
(`stardroid/`), one level up from either `stardroid-v1/` or `stardroid-v2/` —
they describe user-facing symptoms and are not tied to either codebase's internals.
Base all advice strictly on what those documents say — **do not invent steps, settings, or
explanations not found there**. DO NOT SPECULATE that changes in Android APIs or updates to Sky Map
might have been the cause. If in doubt, ask me. Replies need to be limited to 350 characters.

### Complaint replies

- Open with genuine empathy (1 sentence). Use "sorry to hear" phrasing — not "sorry" in a way
  that implies fault. We didn't cause the compass hardware issue.
- Give the relevant fix from troubleshooting.md, concisely.
- When the issue is hardware (compass bias, missing gyroscope) be **clear and firm**: Sky Map
  can only work with what the sensor provides. Don't soften this to the point of implying
  Sky Map might fix it.
- **Do not suggest toggling Magnetic Correction** — it only adjusts for magnetic vs. true north
  offset and is unlikely to help with typical compass accuracy complaints.
- **Do not suggest reinstalling, clearing data, or waiting for a Sky Map update** — none of these
  fix a hardware compass issue.
- **Do not blame Android or firmware updates** — don't speculate about what changed on the user's
  device.
- For users with a persistent/consistent compass offset: suggest the manual compass offset in
  Settings → Sensor Settings (Experts).
- Mention that some phones simply have bad compass hardware — this is worth noting when calibration
  repeatedly fails or the error is consistent across environments.
- When referencing Diagnostics: it shows the sensor's **calibration status**, not accuracy. A
  sensor showing "High" calibration can still point in the wrong direction.
- Close with an offer to help further (point to Diagnostics + email).
- Make sure you vary the wording of the replies, even when addressing similar complaints.
- **Be empathetic, not a doormat.** Empathy is for real problems. When a reviewer is wrong,
  hostile or abusive (e.g. blaming Sky Map for a Play Store setting they enabled, or insulting
  the app), don't apologize and don't say "sorry to hear". Be blunt, polite and factual: correct
  the mistake in one sentence and point to the relevant document.
- **Permission/auto-update complaints:** all permissions are optional and asked in context (see
  the Permissions section of `troubleshooting-llm.md`). Link
  `github.com/sky-map-team/stardroid/blob/master/troubleshooting.md` (Permissions section). App
  auto-updates are a Play Store setting the user controls, not something Sky Map does; say so.

### Classic Sky Map

- **Wants-old-look reviews** (on the main listing): once Classic is public, acknowledge the
  preference and point them to **Classic Sky Map** on Google Play. Say it is the original look, kept
  as is, and that the new Sky Map gets all new features and support. Don't oversell it or
  disparage either app. Do not suggest Classic for compass, location or other complaints, which it
  shares with v2, or for people wanting new features such as the camera overlay.
- **Reviews on the Classic listing:** it is frozen, with no new features and essential fixes only.
  Never promise a feature or a fix date. For feature requests, say Classic won't get them and point
  to the new Sky Map. Troubleshooting advice is the same as for v2 unless the guide says otherwise.
- Classic is quiet by design, so don't mention it to reviewers who haven't hinted at the old look.

### Positive replies

- Warm and gracious, 2–3 sentences.
- *YOU MUST Vary the tone* — don't use the same template for every positive reply.
- A light sky/star pun is welcome but never forced.
- Thank them by name if possible.

### Language

- Write the reply in the **reviewer's native language** (use `review.reviewerLanguage`, or infer
  from the review text if absent). Use US English for English reviews unless you know it's another English locale.
- Always provide an **English translation** for the user's review as well as your response.
- If the reply contains a pun that only works in the native language, **explain the pun in
  English**.

---

## Step 4 — Present proposals for approval

Show each proposed reply in this format:

```
---
Review #N  [Play|App Store]  ★★★☆☆  [language]  [date]
Reviewer: <name>
Original: "<review text>"
[English translation of review: "<translation>" — only if original is not English]

Proposed reply (<language name>):
"<reply in native language>"

English translation of reply:
"<English translation>"

[Pun explanation: <explanation> — only if applicable]
---
```

After showing all proposals, ask: **"Shall I post these replies? You can approve all, approve
specific ones by number, or ask me to revise any."**

---

## Step 5 — Post approved replies

Only after the user approves (all or specific ones), post each approved reply:

- **Play:** `mcp__google-play-reviews__reply_to_review`.
- **App Store:** `python3 -I .claude/skills/skymap.respond-reviews/asc_reviews.py reply <id> "<text>"`.
  Replies go live after Apple's moderation (state `PENDING_PUBLISH`), which is normal. Apple's
  limit is far above 350 characters but keep the same short length. A reply can't be edited later
  without deleting it, so get the text right first.

Confirm how many replies were posted when done.

---

## Rules

- **Propose first, post after approval. No exceptions.**
- **Do not invent troubleshooting advice.** If a complaint doesn't match anything in
  troubleshooting.md, say so honestly and offer the Diagnostics + email fallback.
- **Do not translate the user's approved edits** — if the user rewrites a reply in English, post
  their version as-is.
- App Store reviews can't be sent through the Play tool, and vice versa — match the store to the
  review.
- Historical CSV reviews can be replied to — the CSV contains the full review ID, which is all
  `reply_to_review` needs alongside the package name.
