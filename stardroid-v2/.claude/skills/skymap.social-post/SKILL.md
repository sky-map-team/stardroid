---
name: skymap.social-post
description: Turn a sky event (meteor shower, planet pairing, eclipse, aurora) into ready-to-post content for X, Instagram and TikTok - copy, app screenshots captured from a connected Android phone, and photo-carousel slides - and walk the maintainer through posting. Trigger on "social posts for the Geminids", "make an Instagram carousel", "post about tonight's event", "reply to this tweet about the shower", "draft X/TikTok/Instagram copy", or similar.
dependencies: python>=3.9, adb, Pillow, ephem
---

# Sky Map social posts

Makes the content for X, Instagram and TikTok around a sky event and hands it to the maintainer to
post. **Never post, reply, like or follow for them**: there is no integration, and every post is
the maintainer's call. Work with them step by step; approvals are listed in each step.

Photo carousels are the usual format but not the only one. Single-image posts, replies to other
accounts, phone screen recordings and animations are all in scope; see "Not yet developed".

Files: `scripts/carousel.py` (slides from a JSON spec; `examples/geminids-2026.json`),
`scripts/sky_times.py` (Moon and darkness times for a place), `scripts/phone.py` (adb helper).
Needs `pip install pillow ephem`; use a throwaway venv in the scratchpad if they are missing.
Put generated files in `~/Downloads/<event>-<kind>-<lang>/` so the maintainer can find them.

## 1. Frame the post

Agree: the event and its window, the audience and where they are (a Mexican audience and a UK
one see different Moon-set times), the languages (English first; Spanish if asked; others only if
the maintainer reviews them), and the format. If the event deserves an in-app message and none is
live, offer `skymap.push-announcement` first (`list` shows what is published). Check any claim
against a source before it goes in a post (e.g. the Geminids' "up to 150 an hour" is the ideal
dark-sky rate, so say "up to").

```bash
python3 scripts/sky_times.py --lat 19.43 --lon -99.13 --tz America/Mexico_City --date 2026-12-13
```

The app's Tonight card treats the sky as dark once the Sun is 12 degrees down; `sky_times.py`
prints that row beside the stricter 18-degree one. Quote the app row next to a screenshot of the
card, and say "Moon sets about 22:00" rather than "sets early" when the audience is not the UK.

## 2. Draft the copy

Draft, then get approval: X post, Instagram caption (hashtags), TikTok caption, and, if asked, a
reply for another account. Rules:

- X: 280 characters, and a link counts as 23. Add one link per post. A post with an attached
  image shows no link card (X shows media or the card, not both). Use `https://getskymap.app` for
  English and `https://getskymap.app/es` for Spanish; the site does not detect browser language.
- A new link to a page X has not crawled can show a stale card. If the card is wrong, append
  `?v=2` (then 3...) to force a fresh crawl. Existing posts keep their card.
- A reply to a large account must add something useful (a tip, a time); a bare "download our app"
  is spam. Read the post first: `curl -s https://api.fxtwitter.com/<user>/status/<id>` returns its
  text and counts as JSON (public posts only; sends nothing about the maintainer).
- Spanish and other locales: draft in natural local usage (e.g. "una uña delgada" for a thin
  crescent in Mexico), give the maintainer an English back-translation, and let them approve.
  This copy is not part of the `tm` pipeline.
- Tell them in English what each non-English post says.

## 3. Screenshots from the phone

Use whichever phone is attached (`phone.py devices`; pass `--serial` if several). Sky Map is
`com.google.android.stardroid`. Find controls by label, never by coordinates:

```bash
P=.claude/skills/skymap.social-post/scripts/phone.py
python3 $P info                    # screen, timezone, locale, app version
python3 $P restart                 # clears time travel, open cards and manual mode
python3 $P ui                      # every labelled control on screen (* = clickable)
python3 $P tap "Time travel"       # taps the control whose label best matches (exact first)
python3 $P shot out.png
```

Recipe for an object shot (radiant, planet, comet) at a chosen time:

1. `restart`, then tap "Switch to auto mode" only if the label says it. In sensor mode the view
   follows the phone, and the search chip says "Behind you"; **manual mode** (tap the hand or
   compass button) lets the search point the view at the object.
2. Time travel: tap "Time travel", "Set time", the hour ("10 o'clock"), the minutes ("0 minutes"),
   "PM" if needed, then "OK" and "Go". The clock face is exposed as labelled nodes, so no
   coordinates are needed. The date defaults to today ("Set date" changes it).
   Pick a time when the object is well above the horizon (about 30 degrees or more); a daytime
   shot shows "Below the horizon" and a black sky.
3. Tap "Search", `type` the name (clear old text first, or autocorrect garbles it), tap the
   result. The view centres on it.
4. Dismiss the target chip, and if the object's icon overlaps a star's label, rotate the view;
   the label placement changes with it. Panning moves the sky about twice as far as the finger
   (`swipe` takes screen fractions): nudge in small steps and re-shoot.
5. Crop out everything that is not sky: toolbars, the RA/Dec debug panel, the time-travel bar,
   the status and nav bars (`phone.py crop in.png out.png X Y W H`, or PIL). 4:5 suits Instagram.

Before using any image, look at it. **Nothing personal may appear**: the "Location set to ..."
toast, a place name, the date shown in the time-travel bar, an unrelated notification. Other
screens worth a shot: the Tonight sheet (swipe up from the bottom; crop to the card, not the
rows below it) and the object's info card. For a localised shot use
`phone.py locale es` (per app, leaves the system alone), and put it back with `locale reset`;
untranslated strings show in English, so check the shot before promising a Spanish version.

## 4. Build the slides

Copy `examples/geminids-2026.json`, point it at the screenshots, edit the text, run:

```bash
python3 .claude/skills/skymap.social-post/scripts/carousel.py spec.json
```

It writes `instagram/slide-N.png` (1080x1350) and `tiktok/slide-N.png` (1080x1920, bottom 20%
left clear for TikTok's UI). Slide types: `cover`, `card`, `steps`, `photo`, `brand`. The `brand`
slide takes the site's sharing image (`web/public/og.png`; a Spanish one is `og-es.png`). Show
the maintainer a contact sheet of each size and iterate before they post. Typical order: cover,
the Tonight card, how to see it, where to look, brand.

## 5. Hand off to the maintainer

- **X:** `pbcopy` the text and open `https://x.com/intent/post?text=<urlencoded>` (add
  `&in_reply_to=<id>` for a reply). Reveal the image with `open -R <file>` so they can attach it.
  They must press Post; check the card or image looks right first.
- **Instagram (laptop):** instagram.com, Create, Post, select all images in order, 4:5, paste
  the caption, optional alt text, Share. Links in captions are not clickable (bio link is).
- **TikTok (laptop):** tiktok.com, Upload; it accepts photo sets. Add the caption and check the
  privacy setting (new accounts can default to "Only me"). For sound, a business account is
  limited to the Commercial Music Library (a famous space song will not be available or may be
  muted later); search "ambient", "cosmic", "cinematic", and avoid lyrics over text slides.
  Posting without sound is fine.

## 6. Afterwards

Reset the phone (`phone.py restart`, `phone.py locale reset`), say what is outstanding (merge
PRs, translations at release), and open an issue for any app bug noticed while capturing (e.g.
a missing plural in the Tonight sheet). If a screenshot exposed an untranslated string, mention it.

## Gotchas learned

- A fresh `restart` clears manual mode, time travel and open cards; stray taps on the sky open a
  star's info card (`ui` first, and tap by label).
- The sheet at the bottom and the debug panel move controls; re-run `ui` after any change.
- `/es` and the other locale pages need their own sharing image, or they reuse the English one.
- `tm translate` and the in-app strings are separate from social copy; do not run it for posts.

## Not yet developed

Phone screen recordings (`adb shell screenrecord`, or scrcpy), animated slides or short
animations, and per-locale carousels beyond English and Spanish. When the maintainer does one,
record what worked here, as the steps above were.
