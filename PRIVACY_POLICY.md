# Privacy Policy

**Last Updated:** 1 January 2027

This policy covers Sky Map on Android (Google Play and F-Droid), on iOS (the App Store), and this website, getskymap.app.

## Who is responsible for your data

Sky Map is published and operated by **Penterakt LLC**, which is the data controller for any
personal data processed through the app. Questions about this policy, or about data the app may
hold about you, go to [skymapdevs@gmail.com](mailto:skymapdevs@gmail.com).

Sky Map is open-source and community-built. Contributors to the project do not receive or
process your data; where this policy says "we", it means Penterakt LLC.

## In short

- The F-Droid version sends no usage statistics. The Google Play and iOS versions send usage
  statistics, not linked to your name or account, to Firebase Analytics. You can turn this off
  in Settings.
- Sky Map has no accounts, no ads, and does not use the advertising identifier. It does not
  track you across other apps or websites.
- Your location is used on your device to draw the sky. It is also sent to your phone's
  geocoding service to name the place (see **Place names**), to a map service for the picture on
  the location screen (see **Map images**) and, only if you turn it on, to fetch the cloud
  forecast (see **Cloud forecast**).

## Analytics

Sky Map uses **Firebase Analytics** (provided by Google) to help us understand how people use
the app. It is part of the Google Play and iOS versions, not F-Droid. We use this information
to improve the app and for no other purpose. We share it with no one other than Google, which
processes it for us.

### What we collect

Firebase Analytics collects the following about how the app is used. None of it includes your
name, email address, or any account, because Sky Map has none.

These are the categories of data collected. The exact events are defined in Sky Map's open-source
code
([`AnalyticsEvents.kt`](https://github.com/sky-map-team/stardroid/blob/master/stardroid-v2/shared/model/src/commonMain/kotlin/com/google/android/stardroid/analytics/AnalyticsEvents.kt)),
which anyone can read. If the categories change, we will update this policy.

- **Usage patterns**: when you launch the app (hour of day, day of week), how long each
  session lasts, and which features you open (gallery, time travel, settings, etc.). For the
  compass screen this includes which part of the app you reached it from.
- **Search terms**: the text you type when you search, the name of the object you pick,
  whether the search succeeded (and, if not, a fixed label for why: nothing matched, the
  object has no position, or a satellite is not tracked), where on the search screen you picked it (one of: typed,
  recent, browse, up now, saved or did you mean; this is a fixed label, never your text),
  and, when the on-screen guide reaches the object, how many seconds that took and whether
  the map was following your phone or moved by hand. We use
  searches that find nothing to learn what people are looking for, which is how we found
  out that Sky Map needed to understand "the big dipper". Searches are unlikely to contain
  personal information, but whatever you type is logged.
- **Feature interactions**: which sky layers you toggle, which time travel events you select,
  which gallery images you view, whether you use manual or automatic sensor mode, which
  announcements you see or dismiss, which options you choose on the Support screen, and
  whether the reminder about your phone's compass accuracy is shown, closed (with how many
  times you have closed it) or turned off, and where you opened the Tonight sheet from (the
  menu, a widget, a notification or a link) and which of its buttons you tap, with the id of
  the object concerned (for example "planet/mars"), whether you tap its share button (a bare
  count: nothing about the image, the objects on it or your location is recorded; the image
  itself is never uploaded to us), and when you save an object with an info
  card's bookmark or remove it from Saved, with the object's name.
- **Sky controls**: the "Faintest object" limit you settle on (rounded to half a magnitude)
  and whether it came from the slider, a preset (City, Suburb, Country, Dark) or "Check my
  sky"; the steps of "Check my sky" (opened, finished with which group, cancelled, "I can't see
  any", or why it was unavailable, such as daylight); whether you open the "About magnitude"
  explanation; and the on/off state of the sky display switches. These record only your choices, never your location or the time you were looking.
- **Device capabilities**: which motion sensors your device has (accelerometer, gyroscope,
  magnetometer, rotation vector) and which sensor path is active. This helps us understand
  which hardware to support. On Android this includes whether you navigate by buttons or
  gestures.
- **Compass orientation check** (Android): if your phone has a compass and is finding its
  location automatically, whether the compass readings look wrongly oriented compared with the
  Earth's magnetic field where you are. The answer (yes, no or couldn't tell) is worked out on
  your phone; neither the readings nor your location are sent.
- **Settings snapshot**: key preference values at each session start (e.g. whether gyro is
  disabled, sensor speed/damping, night mode state). This helps us understand which settings
  people actually use.
- **Satellite download results**: if you turn on the satellite layer, whether a download of
  orbit data failed (with the server's error code, or "timeout" if the server did not respond,
  and when the app will try again) and, for each successful download, a bare count
  with no details. We use these to spot problems and to estimate how much load Sky Map puts on
  the data provider.
- **Cloud forecast**: whether you turn it on or off (answering "Not now" the first time counts
  as off), and a bare count, with no details, each time a request for it fails.
- **Graphics engine**: which of the two sky renderers the app is using (classic or enhanced),
  so we can see how many people use the enhanced one and whether it falls back on some devices.
- **Language**: your device locale (e.g. `en-US`) to help us prioritise translations.
- **Install version**: for new installs only, the app version you first installed. This helps
  us understand user retention across releases.
- **Device and install details**: the device and system model, the app version, and a random
  identifier that Firebase creates for each installation of the app. The identifier is not linked
  to your name, your Apple or Google account, or other apps. Google also uses your IP address to
  work out your approximate country or city. According to Google, it does not log or store the
  address in its analytics data.

### What we do NOT collect

- **Your device's location**: your location (whether entered manually or from GPS) is never sent
  to analytics. Google derives an approximate country or city from your IP address, as
  described above.
- **Your precise location**: Sky Map only asks your phone for an approximate location (Android's
  approximate-location permission; on iOS, accuracy of about a kilometre), so it never has your
  precise position. If you type in a place yourself, the app has whatever you typed. Your
  phone's own location service, including Google's on Android devices, works under its own
  privacy policy.
- **The advertising identifier**: Sky Map never reads the advertising ID (IDFA on iOS) and
  never asks permission to track you.
- **Your name or contact details**: Sky Map has no accounts and never asks for them.
- **Contacts, photos, camera images, microphone, health data, or payment details.**

### How the data is used

Firebase Analytics compiles statistical reports for us that tell us things like which features
are popular, which device capabilities are common, and how session length varies across users.
This helps us decide which features to improve, which languages to support, and when to drop
support for obsolete hardware.

### How long it is kept

Google keeps event-level data for 14 months, the maximum its settings allow, and then deletes it.

### Opting out

You can turn this off at any time with **Settings → Send usage statistics**. Turning it off
suppresses all analytics collection, including Firebase's own automatic events. Settings is
available once you have accepted the terms on first launch. Until then, Firebase's automatic
events (such as the first time the app is opened) and whether you accepted or declined the
terms are recorded.

For more information on Firebase Analytics see https://firebase.google.com/support/privacy.

## Camera and sky pictures

Where through-camera mode is available, Sky Map uses the camera to show the real sky behind the
map, and only after you turn the mode on and allow camera access. The live view is processed on
your device (including measuring how bright it is, so the map stays readable). It is never
recorded or sent anywhere.

If you tap the shutter button, Sky Map takes one photo, combines it with the map on your device, and
passes the result to the app you choose, which then handles it under its own privacy policy. On
Android the picture you pick is also saved to your device, in Pictures/Sky Map. On iOS it is saved
to Photos only if you choose Save Image, and Sky Map asks only to add pictures, so it can't see the
photos you already have. With sharing turned off in Settings, the picture you pick is only saved.
Sky Map does not add your location to the picture. Keep in mind that a picture of the sky can itself hint at where and when it was made.

We receive neither the camera view nor the pictures.

## Place names

To show the name of where you are, Sky Map asks your phone's own geocoding service, normally run
by Google on Android and by Apple on iOS. It sends your coordinates when the app gets a new
position, including the first after it starts, and when you enter one by hand. If you type a place
name, that text is sent to find its coordinates. This applies to all versions, including F-Droid,
where the phone may have a different geocoding service or none. The service's own privacy policy
covers what it does with these requests.

## Map images (Geoapify)

On the location screen, Sky Map shows a map picture of the place you have chosen or that your
device found. To get it, the app requests an image from **Geoapify**, a mapping service, and the
request contains your location rounded to three decimal places (about 100 metres at the
finest). The location Sky Map starts from is already approximate, as described above, unless
you typed a place in yourself. This applies to all three versions of the app. The request also
reveals your IP address to Geoapify, as any request over the internet does. No other personal
data is sent, and we run no server that receives these requests. See Geoapify's privacy policy
at https://www.geoapify.com/privacy-policy for how it handles them.

## Cloud forecast (Google Play and iOS versions)

Sky Map can show the hours of tonight when the sky may be clear. The feature may not be available
to you yet. It is off until you turn it on: nothing is sent unless you agree in the dialog that
explains what it sends. The F-Droid version does not have it.

- **When:** only when you open the Tonight sheet, and only if the app has no recent forecast for
  your area stored on your device. Widgets, notifications and background work never request one
  on their own; tapping one to open the Tonight sheet counts as opening it.
- **What is sent:** your location rounded to a grid of 0.25 degrees, which is at most about 28 km
  (17 miles) a side. The request also carries the Sky Map version and platform, and no account or
  identifier.
- **Who receives it:** our server, which runs on **Cloudflare**. As with any request over the
  internet, Cloudflare sees your IP address. We don't record who asked. Cloudflare may keep a
  sample of requests, for up to 31 days, including the IP address and the rounded location, and
  we can see these samples in its dashboard.
- **Where the forecast comes from:** our server asks **Open-Meteo** and sends it the rounded
  location only, not your IP address. Open-Meteo says its server logs may hold coordinates for up
  to 90 days; see https://open-meteo.com/en/terms.
- **Turning it off:** **Settings → Cloud forecast**. Turning it off stops the requests.

## Other requests the app makes

- **Remote configuration (Google Play and iOS versions):** when you open it, at most about every
  12 hours, Sky Map fetches settings and announcements from Firebase Remote Config. The Google
  Play version also does this about once a day in the background if you haven't turned
  announcements off and you have a widget, or a meteor-shower, tonight, eclipse or
  satellite-pass alert turned on. If you have turned on the satellite layer, Sky Map also checks
  Remote Config just before each satellite download, which can happen in the background. That
  request goes to Google and carries the app version, device details and a Firebase installation
  identifier. The usage statistics switch does not turn it off.
- **Satellite data (Android and iOS):** only if you turn on the satellite layer, which starts off,
  Sky Map downloads orbit data from CelesTrak (celestrak.org). On iOS this happens when you open
  the app and the data is several days old, or occasionally in the
  background when the system allows it. The request shows your IP
  address and the Sky Map version and platform (Android or iOS) to that service and contains no
  location.

## Sending us an AR photo (testing builds)

While we tune the camera (AR) mode, some testing builds offer **Send to developer** after you
take a photo. Nothing is sent unless you tap it and then send the email your mail app opens. The
email goes to skymapdevs@gmail.com with the picture attached, and shows us your email address.
The picture shows whatever the camera saw, and text printed on it records your phone model, the
time, the direction the camera pointed and camera settings, from which your rough location can be
worked out. We use these only to improve the app. Email us to have yours deleted.

## Notifications

Sky Map can remind you about meteor-shower peaks, what is worth seeing tonight, satellite passes
and lunar eclipses. They are off until you turn them on, and Sky Map asks your device for
permission only then. The reminders are worked out on your device from your saved location and the
satellite data it already holds, and nothing about them is sent to us or to anyone else. On iOS
they are scheduled a few nights ahead and delivered by the system. Switching them off in Sky Map,
or in your device's settings, stops them.

## Tips and donations

- **iOS:** the optional tips on the Support screen are in-app purchases made through Apple.
  Apple processes the payment and holds your payment details. We receive only totals in
  Apple's sales reports. We never see your Apple ID, your name, or your card.
- **Android:** the Support screen links to Buy Me a Coffee, an external service with its own
  privacy policy. The link tells Buy Me a Coffee that the visit came from the app. Anything you
  give there is handled by that service and not by the app.

## Backup

The search screen keeps your last eight searches on your device for its **Recent** list, and
the objects you save with an info card's bookmark for its **Saved** list. The lists are not
sent to us; analytics records only the events described under **Analytics**. **Clear** on
Recent removes your searches, and the bookmark removes a saved object.

- **Android:** Sky Map uses Android's built-in backup: your app settings, including your saved
  location if you entered or granted one, your recent searches and your saved objects, are
  eligible for Google's encrypted cloud backup and for device-to-device transfer when you set
  up a new phone. This is intentional: it means your saved location and preferences carry over
  automatically to a new device. This data is handled by Android's backup system, not by
  Penterakt LLC or Firebase Analytics, and only Google and (for device transfer) you have
  access to it. You can turn off backup for Sky Map, along with any app, from your device's
  system backup settings.
- **iOS:** Sky Map's settings, including a saved location, your recent searches and your saved
  objects, are part of your normal iPhone backup (iCloud or a computer), which Apple handles.
  They are not available to Penterakt LLC.

## This website

The website at getskymap.app is hosted on **Cloudflare**. To serve pages, Cloudflare processes
your IP address and browser details, as any web host does. We use **Cloudflare Web Analytics**
to count visits and see which pages and referring sites they come from. It sets no cookies and
does not track you across sites, and we see only aggregate counts, not individual visitors.

- **Store links:** the Google Play button carries a campaign tag so Google can tell us how many
  installs came from the website. The tag is not linked to you by us.
- **Support link:** the Support link goes through a page on this site (so we can count how many
  people use it) and then to Buy Me a Coffee, an external service with its own privacy policy.
  Anything you give there is handled by that service, not by us.
- **No accounts, no ads, no forms.** The website collects nothing else from you.

## Changes to this policy

If this policy changes, the date at the top will change with it, and the new version will be
published at the same address.
