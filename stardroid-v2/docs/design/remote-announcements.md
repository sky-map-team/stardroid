# Remote announcements

Status: built on Android and iOS, flag-gated (`Experiment.ANNOUNCEMENTS`, on by default
except on fdroid, which has no source of messages). iOS has
the dialog and the Tonight sheet only (see [iOS](#ios)).

Ad-hoc messages that cannot be baked into a release ("strong aurora tonight", "Saturn is
unusually bright"), authored in Firebase Remote Config and shown on up to three surfaces.

## Decisions

- **Delivery: Remote Config.** Author messages a day ahead. FCM is the upgrade path for
  same-hour alerts (see below).
- **Few installs poll in the background (#1498).** The Spark plan allows 100,000 fetches a day,
  and a 12-hour poll from every install made about 2.6M. On Android `AnnouncementWorker` now
  runs daily, and only for installs with a widget placed or an alert on (shower, tonight digest,
  eclipse or satellite pass) that haven't opted out. Everyone else fetches when the app is
  opened. A process start doesn't fetch by itself.
- **So flags can be stale in the background.** An install that doesn't poll learns of a flag
  change when next opened (or at its next satellite download, which checks first).
- **gms and iOS only.** fdroid binds `AnnouncementSource.None` through `FlavorEdges`, so it makes no
  request and shows nothing.
- **Localization: per-locale map in the payload.** The app walks `LocaleSpec.fallbackChain`
  (`pt-BR` → `pt` → `en`). A message with no matching language and no `en` is dropped.
- **Targeting: time window plus Firebase RC conditions** (country, app version). No in-app
  latitude filter yet; an aurora message goes to everyone the RC condition selects.

## Payload

One RC string parameter, `announcements`:

```json
{ "v": 1, "messages": [ {
  "id": "2026-10-aurora-1",
  "start": "2026-10-03T16:00:00Z", "end": "2026-10-04T10:00:00Z",
  "surfaces": ["notification", "widget", "interstitial"],
  "min_version": 1760,
  "text": { "en": {"title": "...", "body": "..."}, "de": {"title": "...", "body": "..."} },
  "action": { "type": "open_sky" }
} ] }
```

- `id` is the dedup key. A corrected message needs a **new id**, or devices that already saw the
  old one will not see it again.
- `surfaces` picks where it may appear. Unknown surface names are ignored.
- `min_version` is an Android versionCode. iOS skips any message that sets one above 0.
- `action` is `open_sky` (default) or `{"type":"search","arg":"Saturn","object":"planet/saturn"}`.
  `object` is the catalog id, so the search works in every language; builds that know the id
  aim at it, and fall back to searching `arg` (the English name) if they don't. Builds before
  ids ignore `object` and search `arg`, so always give both. `arg` alone still works, but only
  finds the object where its English name is searchable (English devices, and locales that
  don't name it). A coordinate search (`"arg":"17h 15m, +12.0°"`) has no id.
- At most 3 messages are kept (newest `start` first). Malformed messages are dropped one by one;
  a malformed document yields nothing. The size is not a constraint: Remote Config allows far
  more than a payload of three fully translated messages (about 7 KB each).

## Dedup (`AnnouncementPolicy`)

- Notification and interstitial are **interruptive**: a message fires on at most one of them.
  Posting the notification suppresses the dialog, and showing the dialog suppresses a later
  notification.
- A notification the system blocks (permission or channel) is not recorded as shown, so the
  interstitial takes over.
- The **widget is passive** and exempt: it carries the message until `end`.
- **Dismiss** in the dialog hides the message on every surface.
- Seen-state is one JSON preference (`announcement_seen`) in the shared settings DataStore,
  pruned 14 days after a message leaves the payload.

## Surfaces

- **Notification**: channel `announcements`, id 45, from `SkyNotification` (never replaces a shower alert, digest, pass or eclipse alert).
  Held back 22:00–08:00 local and re-run at 08:00.
- **Widget**: banner row under the Sky Tonight header; refreshed by the worker.
- **Interstitial**: after the EULA / welcome / What's New gates clear, once per process on
  Android and once per open on iOS.

## Controls

- `Experiment.ANNOUNCEMENTS` (`announcements_v2_enabled`) is the remote kill switch. Builds
  before #1498 read `announcements_enabled`.
- `Settings.announcementsEnabled` (default on) is the user's opt-out, in Settings → Other.

## iOS

iOS can't count on running in the background, so it checks when it is opened. Push is out of
scope (ios-platform-surfaces.md §5.4).

- **Fetch on each foreground**, flag on or off, because it is also the flags' fetch. Same 12 h
  throttle, so most opens are answered from the cache. A background launch never fetches.
- **Wait up to 3 s, then decide** (`AnnouncementViewModel.onAppOpened`). Deciding at once would
  always show the previous open's news; with no limit a dialog could pop up in mid-use. A reply
  that comes later shows in the sheet, and in the dialog at the next open.
- **The dialog is per open, not per process**, since an iOS process can be suspended for days.
  Still one message at a time and each only once. It waits for the startup gates, the version
  banner, and a bare map (no page, search, sheet or card). One left up is withdrawn at the next open if it is no longer
  live.
- **The Tonight sheet** lists every active message, as on Android.
- **No notification and no widget banner.** A message that lists only those surfaces appears
  just in the sheet. To interrupt on iOS it must list `interstitial`.
- **Same key and flag as Android**, so whatever is live for Android applies to iOS from the
  first release with this code. To hold iOS back or word it differently, add a Remote Config
  condition on Platform = iOS to `announcements_v2_enabled` or `announcements`. The publishing
  script edits only the default values, so a condition's value is edited in the console, and
  `disable` does not override one.
- **`min_version` fails closed.** iOS build numbers restart with each release, so none compares
  with a versionCode. Target iOS versions with a Remote Config app-version condition.
- **The kill switch** turns surfaces off as soon as a fetch activates, and on from the next
  launch, as the flags are frozen for a launch (`announcementsOn`).
- **Fetches run one at a time** (`SerializedFlagSource`). Firebase answers a fetch made during
  another with success and the old values, which the satellite kill switch would take as fresh.
  Whoever asks during a fetch shares the next one, so at most one waits. When both are due,
  that costs a second request, and a first fetch slower than the satellite gate's 10 s skips
  that open's download (fails safe).

## Publishing

**The repo is the source of truth.** `announcements/` holds every message, past and future;
Remote Config is only where the current set is deployed. Tool: `tools/announcements/announcements.py`
(driven by the `skymap.push-announcement` skill). It edits the `announcements` parameter in the
Remote Config template of Firebase project `sky-map-1286`, which gms and iOS both read.

```
announcements/
  messages/<id>.json        id, start, end, surfaces, min_version, action (no text)
  i18n/strings.json         English: "<id>.title" and "<id>.body"
  i18n/strings_<tag>.json   one overlay per locale, same keys
```

The text is split out so `tm` can translate it (`json-flat` source `announcements` in
`.tmconfig.toml`); the tool merges it back into the `text` map. File name must equal the id.
Expired messages stay in the repo as history.

- `validate` (offline, runs in CI): the app parser's rules or stricter (timestamps need seconds), unique ids, file name = id, `object`
  exists in `source-data/objects.json`, every message has a body, every i18n key belongs to a
  message. Warns when a primary locale is missing, and when more than 3 are current or upcoming
  (a warning because it depends on the date; `sync` refuses it).
- `sync` publishes what should be live (messages whose `end` is still ahead, newest `start`
  first). It shows the diff against the live template first. It refuses to change the text of
  an id that is already live, and to drop an unexpired live message that has no file in the
  repo (one published from the console) unless `--allow-drop <id>` is passed. It publishes the
  checkout it runs in, so run it from up-to-date master. An urgent message may go out from its
  PR branch, but only if the dry run lists every message that should be live: a merged message
  the branch lacks is not published, and the drop guard can't catch that until it is live.
  `remove <id>`, `enable`, `disable`, `list` act on the live
  template directly, for emergencies. Everything is a dry run unless `--publish` is passed.
- Flow: a PR adds the message files and translations, then `sync --publish` after merge.
  Translate a message before its first `sync`: a locale added to a live id later is a text
  change, which `sync` refuses.
- Auth is `gcloud auth print-access-token`; the account needs Remote Config write access.
  The PUT is unconditional, so the script re-checks the template version just before it.
  Publishing stays local; CI never holds the credential.
- Devices fetch at most every 12 h (polling ones daily) and can't be recalled, so set `start` a day ahead and use a
  new `id` for any corrected text. `disable` is the emergency stop. If the console and the repo
  disagree on a message in the repo, the next `sync` overwrites the console.
- There is no targeting in the app. Region-specific messages need a Remote Config condition
  added by hand in the console.

## Not built

- iOS notifications. Either push (APNs or FCM: new infrastructure and a privacy change), or a
  local notification scheduled at an open for a message whose `start` is still ahead, which
  can't be recalled until the app is next opened.
- The iOS widget banner. The extension can't read Remote Config, so the app would mirror the
  messages into the App Group.
- FCM topic push for same-hour alerts. It would plug in behind `AnnouncementSource` by
  triggering an out-of-band `AnnouncementWorker` run.
- Latitude-band targeting using `Settings.savedLocation`.
- A short body for the widget. The banner shows a one-line title and a two-line body, so a
  message written for the notification or dialog truncates there. Until this exists, author
  two messages: a short `widget`-only one and a longer `notification` + `interstitial` one,
  each with its own `id`. A `short_body` per locale, used by the widget when present, would
  let one message do both.
