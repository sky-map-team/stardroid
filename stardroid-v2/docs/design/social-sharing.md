# Detailed Design: Social Sharing (captions, branding, formats, events)

**Status: PROPOSED.** Nothing here is built. Decision numbers are unassigned.

The goal is for users to post their Sky Map images to X, Instagram and TikTok and for that to
bring in new users, with no hosting, moderation or account system on our side. Later we may
curate and mirror some posts on getskymap.app.

This builds on two existing designs and does not replace them:
- `SkyShare` (camera-ar-mode.md Part 3, camera-ar-launch.md §4.5) shares *a view*: overlay and
  side-by-side layouts, a branding footer and the `getskymap.app` link (D110).
- [share-object-card.md](share-object-card.md) shares *an object* and builds the link targets.

**The sharing switch.** Settings → Sharing (`Settings.sharingEnabled`, default on) turns off every
way out of the app: the Tonight/info-card share and the AR photo's share sheet. The support page's
"share the app" stays. Off, the buttons are hidden; the AR shutter still takes the photo and saves it to
Pictures, but never opens the share sheet. **Every new share feature must honour it** (hide the
entry point when it is off), alongside its experiment flag.

## 1. What exists, what is missing

| Today | Missing |
|---|---|
| Overlay and side-by-side layouts, flag-gated (`SHARE_SKY`) | Any description of what is in the picture |
| Branding footer + `getskymap.app` link in the image | Caption text, hashtags, handle |
| `EXTRA_TEXT` = invitation + store link | Per-platform behaviour (see §2) |
| 18 MB-class bitmaps capped at `MAX_SHARE_EDGE_PX` | Social aspect ratios (4:5, 9:16) |
| | Video |
| | Any measurement of shares |

## 2. What the platforms actually do with a share

This decides the design, so check it on real devices before building on it (see §9):

- **X**: honours `EXTRA_TEXT`. Hashtags and `@handle` pre-fill reliably.
- **Instagram and TikTok**: from a generic `ACTION_SEND` / `UIActivityViewController` they take
  the image or video and, as far as we know, **drop the text**. A pre-filled caption does not
  survive. Instagram Stories has its own intent that accepts a sticker and a link, with no OAuth.
- No platform lets us force its "tag account" UI. An `@handle` in the caption is the only tag.

Consequence: **the picture must carry the branding and the description, because the caption may
not arrive.** Text is a bonus for X; the clipboard (§4) covers the rest.

## 3. In-image branding and labels (the main lever)

1. **Handle in the footer.** Add the `@` handle next to the wordmark in the existing footer. It
   survives screenshots, reposts and platforms that strip text. Only X has an account today;
   Instagram and TikTok accounts must be created first (§11 step 0), ideally with the same
   handle. The footer is only as good as the handle is consistent. Fall back to `getskymap.app`
   if no handle is free everywhere.
2. **A caption line naming what is in the picture**, drawn into the image: "Jupiter · Saturn ·
   Orion". The same string feeds the text caption (§4). This is the part users cannot easily
   write themselves and the part that makes a post informative rather than pretty.
3. **Subject selection.** Name at most three objects, in this order: the selected object, then
   planets and the Moon above the horizon inside the field of view, then the constellation
   centred in view. Use the existing hit-test geometry (`IdentifyGeometry` inverts the shared
   projection) to ask "what is inside the view rectangle" rather than inventing a new query.
   Omit the line when nothing qualifies; never fall back to a guess.
4. **Opt-out.** A single Settings toggle, "Add Sky Map credit to shared images", default on,
   removes the handle and wordmark strip but not the labels. People who share with friends should
   not feel advertised at, and a visible control is cheaper than the one-star review it prevents.

Night mode: the shared image always uses the normal palette (same ruling as share-object-card.md
§6). A red-light image in a feed is confusing.

## 4. Caption text and the clipboard

Build one caption string: `<subjects line> #SkyMap … @handle <link>`.

- **X and any target that takes `EXTRA_TEXT`**: pass it as the text.
- **Everything else**: also copy it to the clipboard when the user shares, with a short toast
  "Caption copied". On Android 13+ the system already shows a clipboard confirmation, so check the
  toast does not double up. Copying on a share the user did not complete is a mild surprise;
  copy only after the chooser returns a chosen target where the platform tells us (Android's
  `EXTRA_CHOSEN_COMPONENT` via a `PendingIntent` result; iOS's activity-completion handler).
- **Hashtags**: hashtags cannot be claimed or reserved, only checked for crowding and used
  consistently. `#SkyMap` has about 38K Instagram posts (checked 2026-12-05): small enough to be
  findable, and shared with other users. Use it as the discovery tag; check its Top tab on
  Instagram and TikTok, and its Latest on X, for unrelated content. Add a branded tag only if
  that content is a problem. Pick the tags and keep them. Do not
  stuff tags: three at most. A short descriptive caption plus few tags is what TikTok recommends.
- **Link**: the object link from share-object-card.md when a single object is the subject, else
  the store link. No UTM parameters, per share-object-card.md §7; attribution lives on the
  store buttons.
- Strings are US English; translation is the maintainer's call (ask before `tm translate`).
  Object names come from the catalog and are already translated.

## 5. Formats

- **4:5** for feeds (X and Instagram feed) and **9:16** for Stories, Reels and TikTok.
  The composite today is whatever shape the screen is. Add a format choice to the existing
  layout sheet, or pick from the share target, and centre-crop from the capture
  (`centerCrop` already exists in the common geometry).
- Keep the subject and the footer inside the safe area of each ratio: Stories and TikTok cover
  the top and bottom of the frame with their own UI.
- **No-camera share card** ("my sky right now" and "the sky on my birthday", the latter using
  time travel). It needs no camera, so it works indoors, in daylight and on iOS without AR, and
  it is the cheapest way to test the whole share loop before AR launches. This is `SkyShare`'s
  map-only slice with the §3 labels.

## 6. Video

The question is whether it works at night. **Not with the camera:** camera-ar-mode.md already
records that the sensor sees almost nothing in the dark; a video would show a black frame with
the overlay, and phone video of stars is noisy and dim. Don't build a camera-video feature.

What does work is **video of our own render**, with no camera:
- A 5–10 second clip of the sky rendering: a slow pan to a planet with its label, or a time-lapse
  of the sky turning via time travel (a night's rotation in seconds, a planet's path across a
  month, the ISS crossing). It looks the same at midday or indoors and needs no permission.
- Capture is frame-by-frame offscreen rendering, not screen recording: step the clock, render,
  encode. That keeps it deterministic and 60 fps whatever the device can do live. Android encodes
  with `MediaCodec`; iOS with `AVAssetWriter`. Encoding lives in the platform edge, the choreography
  (camera path, clock steps, label timing) in common code.
- It is a real piece of work (two encoders, memory, thermal) and its payoff is a guess. Treat it
  as a spike after stills have shipped and we can see whether people share at all. Success
  measure for the spike: does a 6-second time-lapse beat a still in shares per tap on the
  analytics event below?

## 7. Events and prompts

We already have remote announcements (remote-announcements.md). A "share your Perseids" or
"share the eclipse" prompt during an event will beat an evergreen button: people post what is
happening now.

- Reuse an announcement with a share action rather than a new notification system.
- Event objects with info cards (showers, eclipses, conjunctions) already have object links
  (share-object-card.md), so the shared link can land on that event's page.
- Do not prompt for sharing unprompted otherwise.

## 8. Privacy, measurement, safety

- **Strip location.** Shared images carry no EXIF GPS (we composite into a new bitmap, so confirm
  nothing is copied across), and the caption never contains place names or coordinates. Live facts
  that depend on location appear only as in share-object-card.md §2.1.
- **Analytics.** One event, `share_sky` already exists as a label; extend it with the share
  *format* and the chosen target app's package only if that stays coarse (`x`, `instagram`,
  `tiktok`, `other`), never the raw package list. We cannot see the resulting posts and should not
  try. Per AGENTS.md Privacy, update `PRIVACY_POLICY.md` (and its date line), check `eula.xml`,
  `TERMS.md` section 3, `PrivacyInfo.xcprivacy` and the store forms, and say so in the PR.
- **Clipboard.** Writing to it needs no permission; we never read it.
- **No posting on the user's behalf.** No OAuth, no tokens, no background posting. Everything goes
  through the system share sheet, so there is no API cost, review process or token storage.

## 9. Verify first (a half-day spike)

On one current Android and one iPhone, with Instagram, TikTok and X installed, share an image
with `EXTRA_TEXT` and confirm per app:
1. Is the text pre-filled, dropped, or does it break the share?
2. Does the Instagram Stories intent accept our image and a link sticker?
3. Do 4:5 and 9:16 images crop as expected?

The answers set whether §4's clipboard path is essential or a nicety.

## 10. Mirroring posts on the website (later)

- **A tag is not a licence.** Never download and republish. Use each platform's official embed
  (oEmbed), or ask the poster in a comment and keep their reply.
- Embeds load third-party scripts on getskymap.app. That is a privacy-policy item
  (`web/README.md` already ties the site to `PRIVACY_POLICY.md`) and affects the cookieless
  analytics claim. A curated page of **links and our own screenshots** with the poster's consent
  avoids it.
- Curate by hand at first. Pulling by hashtag through the APIs is paywalled or restricted on X and
  TikTok. Revisit only if there are enough good posts to justify it.
- Moderation is ours the moment we mirror, so keep the set small and hand-picked.

## 11. Phasing

0. **Create the Instagram and TikTok accounts** (the X one exists). Reserve the same handle on
   all three, with icon, bio and link, even before posting.
1. **Spike** (§9): what the three targets do with text and Stories.
2. **Handle, subject line and opt-out** in the existing footer and share path (§3), behind
   `SHARE_SKY`. Include the analytics extension and the privacy update.
3. **Caption and clipboard** (§4), shaped by the spike.
4. **Formats and the no-camera share card** (§5). Can ship before AR.
5. **Event share prompts** (§7).
6. **Video spike** (§6), only after steps 2–5 show people share.
7. **Website mirroring** (§10), only if there is something worth mirroring.

Steps 2–4 do not depend on AR launching.

## 12. Open questions

- `@skymap` on X is held by an account with no posts since 2014. File a claim through X's
  official inactive-username route (check its current terms; no timeline is promised) and decide
  the footer handle after it resolves. Until then the plan is `getskymap.app` plus `@skymapdevs`.
  Either way the footer prints the exact handle, because people who guess will tag `@skymap` and
  reach the squatter.
- Handle status (2026-12-05): Instagram `skymapdevs` secured. X `@skymapdevs` exists. TikTok
  refused `skymapdevs` (profile shows "can't find that account" yet the rename is rejected), so
  the account is `@sky.map.devs`. Likely causes: TikTok's limit of one username change per 30
  days, or the name held back by a previous owner or a reserved-name list. Retry the rename after
  30 days, then contact TikTok support. Do not print a mismatched handle in the footer: use
  `getskymap.app` plus `@skymapdevs`, and name TikTok's handle only in the bio and the caption
  clipboard text for TikTok shares.
- Which handle? It must be free on all three platforms before the footer is printed. Tag
  decision: `#SkyMap` alone, or plus a branded tag, after the Top-tab check.
- Credit default: on, with the opt-out, or off? On is better for growth and worse for goodwill.
- Is the subject line worth a catalog lookup when an object is *near* but not inside the view?
  Proposal: no, only objects inside.
- Is Instagram Stories worth the platform-specific path, or is it a later nicety?
- Do we want a share button on the object card to carry the same caption and format choice
  (share-object-card.md), or keep that one simple?
