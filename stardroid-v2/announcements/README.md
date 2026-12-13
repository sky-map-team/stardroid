# Remote announcements

Source of truth for the `announcements` Remote Config parameter: what is here is what should be
live, and `sync` makes Remote Config match it. Design, payload and surfaces:
[docs/design/remote-announcements.md](../docs/design/remote-announcements.md). Tool:
`tools/announcements/announcements.py` (Python 3.11+). The `skymap.push-announcement` skill walks
through all of this.

## Layout

- `messages/<id>.json`: one message's metadata. The file name is the id.
- `i18n/strings.json`: the English text, as `<id>.title` and `<id>.body`.
- `i18n/strings_<tag>.json`: each locale, same keys. `tm` translates these (source
  `announcements`).

## Sending a message

1. On a branch, add `messages/<id>.json`:
   ```json
   {"id": "2027-01-quadrantids-1",
    "start": "2027-01-02T12:00:00Z", "end": "2027-01-04T12:00:00Z",
    "surfaces": ["notification", "widget", "interstitial"],
    "min_version": 0,
    "action": {"type": "search", "arg": "Quadrantids", "object": "shower/quadrantids"}}
   ```
   and its `title` and `body` to `i18n/strings.json` and each `strings_<tag>.json`.
   Translate it now: adding a locale once it is live is a text change, which `sync` refuses.
2. `python3 tools/announcements/announcements.py validate` (offline; CI runs it too), then open a
   PR and merge it.
3. From up-to-date master, dry run: `... announcements.py sync`. It prints the live messages
   before and after, and changes nothing.
4. Publish: `... announcements.py sync --publish`, then `... announcements.py list` to check.
   Devices pick it up within about 12 hours.

An urgent message may be published from its PR branch before merging, but only if the dry run
lists every message that should be live: one merged after the branch was cut would be missed.

## Rules

- **Ids are never reused, and live text never changes.** Fix a typo by adding a new id; devices
  that showed the old one wouldn't show it again.
- **At most 3 messages current or upcoming.** `validate` warns, `sync` refuses.
- **Set `start` about a day ahead**, so devices have fetched it in time.
- **Timestamps** need seconds and an offset: `2026-12-13T12:00:00Z`.
- **A search action needs both `arg` and `object`.** `object` is the catalog id, so the search
  works in every language; `arg`, the English name, is the fallback for older builds.
- **Expired messages stay here as history.** `sync` leaves them out; there is nothing to prune.

## Taking a message down

- **For good:** set its `end` to now, merge, and `sync --publish`.
- **One message, fast:** `... announcements.py remove <id> --publish`. The next `sync` brings it
  back unless the repo changes too.
- **Everything:** `... announcements.py disable --publish` (`enable` to undo). Builds from before
  #1498 read `announcements_enabled`: turn that off in the console.
- **A message added in the console:** `sync` refuses to drop it. Add it here, or pass
  `--allow-drop <id>`.

Everything is a dry run unless `--publish` is given. Publishing uses your `gcloud` login, which
needs Remote Config write access; CI only validates and never holds the credential.
