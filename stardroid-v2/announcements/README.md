# Remote announcements

Source of truth for the `announcements` Remote Config parameter. Design, payload and surfaces:
[docs/design/remote-announcements.md](../docs/design/remote-announcements.md). Tool:
`tools/announcements/announcements.py`.

- `messages/<id>.json` holds one message's metadata (window, surfaces, action). The file name is the id.
- `i18n/strings.json` holds the English text as `<id>.title` and `<id>.body`;
  `i18n/strings_<tag>.json` holds each locale. `tm` translates these (source `announcements`):
  translate a message before its first `sync`, since adding a locale to a live id is a text change.
- Ids are never reused. Fix a typo in a live message by adding a new id; `sync` refuses to change
  the text of an id that is already live.
- Expired messages stay here as history.

Needs Python 3.11+. `sync` publishes the checkout it runs in: use up-to-date master.

```bash
python3 tools/announcements/announcements.py validate       # offline; CI runs this
python3 tools/announcements/announcements.py sync           # dry run against the live template
python3 tools/announcements/announcements.py sync --publish
python3 tools/announcements/announcements.py sync --allow-drop <id>   # drop a console-only message
```

Use the `skymap.push-announcement` skill to write and ship one.
