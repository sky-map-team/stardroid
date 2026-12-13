---
name: skymap.push-announcement
description: Compose and publish a remote announcement (aurora tonight, bright planet, etc.) to Sky Map v2 users through Firebase Remote Config. Trigger on "push an announcement", "send a message to users", "tell users about the aurora", "publish announcement", "pull/withdraw an announcement", or similar.
dependencies: python>=3.8, gcloud
---

# Push a Sky Map announcement

Publishes to the Firebase project `sky-map-1286` (gms flavor only; fdroid never sees these).
Background and the exact schema: `docs/design/remote-announcements.md`. **Publishing reaches
up to ~5M devices and can't be recalled from phones that already fetched it**, so always
preview, then get an explicit go-ahead from the user before the real publish.

## Rules to apply before drafting

- **Timing:** devices fetch at most every 12 h (in the background daily, and only with a widget
  or alert on; others when next opened), so a message needs a `start` at least a day
  ahead of when it should matter, and an `end` after the event. Same-day urgency isn't
  supported — say so if the user asks for "right now".
- **`id`:** unique and never reused (e.g. `2026-10-aurora-1`). A corrected message needs a new
  id, otherwise devices that already saw the old text will not show it again.
- **Surfaces:** ask which of `notification`, `widget`, `interstitial` (default: all three).
  Notification and interstitial fire at most once between them; the widget carries it until `end`.
  The in-app Tonight sheet also shows every active message, whichever surfaces it lists, until `end`
  or an in-app dismissal; a message can't be kept out of it.
- **Text:** English is required (`en`) as the fallback. Add other locales the user supplies;
  offer to draft translations for the languages they want, and have them approve before
  publishing. Keep the title short (notification title) and the body to about one or two
  sentences.
- **Action:** `open_sky` (default) or `search`. A search gives both the English name and the
  catalog id: `{"type": "search", "arg": "Saturn", "object": "planet/saturn"}`. The id makes it
  work in every language (a French device searching "Saturn" may find nothing); the name is for
  builds before ids and the fallback when a build's catalog lacks the id. Look the id up in
  `source-data/` (`names/en.csv`), and check the object exists in the shipped catalog. Typed
  coordinates have no id: give `arg` alone.
- **Targeting:** none in the app. For region-specific messages (aurora is high-latitude), tell
  the user to add a Remote Config condition in the console, since this tool publishes the
  parameter unconditionally.
- Keep the active list small: at most 3 messages are used (newest `start` first).

## Workflow

Messages live in the repo (`announcements/`, see its README), so a new one goes through a PR.
Work in a free worktree on a `feature/announcement-<slug>` branch, as for any change.

1. Gather: surfaces, window (`start`/`end` in UTC ISO-8601), `en` title/body, other locales,
   action, optional `min_version` (versionCode floor).
2. Add `announcements/messages/<id>.json` (metadata only, no text; see below) and the text to
   `announcements/i18n/strings.json` (`<id>.title`, `<id>.body`) plus one
   `strings_<tag>.json` per locale. Draft translations for the user to approve; running
   `tm translate` is the maintainer's call, as always.
3. `python3 tools/announcements/announcements.py validate` (offline), then open a PR. CI runs
   the same check.
4. **Dry run** the deploy (default, changes nothing):
   ```bash
   python3 tools/announcements/announcements.py sync
   ```
   It fetches the live Remote Config template and prints exactly what would change, including
   expired messages dropping out. Show this to the user.
5. Only after the user explicitly approves, publish (urgent messages may publish before the PR
   merges; the PR must still follow). `sync` publishes the checkout it runs in, so run it from
   up-to-date master. Publishing from the PR branch is for urgent messages only: check the dry
   run lists every message that should be live, since one merged after the branch is missed:
   ```bash
   python3 tools/announcements/announcements.py sync --publish
   ```
6. Read it back with `list` and report what is now live.

Other commands act on the live template directly, for emergencies:

```bash
... announcements.py list                      # what is currently published
... announcements.py remove <id> [--publish]   # withdraw one message (sync would bring it back)
... announcements.py enable [--publish]        # set announcements_v2_enabled=true (the kill switch)
... announcements.py disable [--publish]       # set announcements_v2_enabled=false (stop everything)
```

`disable` is the emergency stop: devices go quiet once they next fetch, which is within about a
day for those that poll and at the next app open for the rest. Builds from before #1498 read
`announcements_enabled`, which this script doesn't edit: turn it off in the console.
To withdraw one message for good, end-date it in the repo and `sync`. `sync` won't drop a live
message that has no file in the repo (say, one added in the console) unless given
`--allow-drop <id>`.

## Message format

`announcements/messages/2026-10-aurora-1.json` (the file name is the id):

```json
{
  "id": "2026-10-aurora-1",
  "start": "2026-10-03T16:00:00Z",
  "end": "2026-10-04T10:00:00Z",
  "surfaces": ["notification", "widget", "interstitial"],
  "min_version": 0,
  "action": {"type": "open_sky"}
}
```

and in `announcements/i18n/strings.json` (English) and `strings_de.json` etc.:

```json
{ "2026-10-aurora-1.title": "Strong aurora tonight",
  "2026-10-aurora-1.body": "Kp 7 forecast — look north after dark." }
```

## Auth and safety

- Uses `gcloud auth print-access-token`. The active gcloud account needs Remote Config write
  access on `sky-map-1286` (check `gcloud auth list`; `skymapdevs@gmail.com` normally has it).
  If a call returns 401/403, tell the user to run `! gcloud auth login` and retry.
- The script reads the live template, edits only the `announcements` (and, for
  `enable`/`disable`, `announcements_v2_enabled`) parameters, and PUTs the rest back unchanged.
  The API returns no ETag, so the PUT is unconditional; immediately before it the script
  re-reads the template and aborts if the version number moved (someone published in between).
  That narrows, but doesn't eliminate, the window for overwriting a concurrent console edit.
- It never publishes without `--publish`, and refuses any message the app's parser would
  drop (bad dates, no `en`, unknown surfaces, duplicate id).
- Remote Config keeps template version history, so a bad publish can be rolled back in the
  Firebase console (Remote Config → history) — but phones that already fetched it keep it
  until the next fetch.
- Commit message files; never commit tokens.
