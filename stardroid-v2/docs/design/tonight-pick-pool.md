# Tonight's Pick: Pool and Observing Notes (draft)

**Status: DRAFT for maintainer review.** Companion to
[tonight-sheet-redesign.md](tonight-sheet-redesign.md) §6. Work item **W6** copies this list
into `source-data/`.

Each row below becomes:

- a `featured` block on the object's entry in `source-data/objects.json`:
  `"featured": {"equipment": "<equipment>", "interest": <interest>}`, plus
  `"needs_dark_sky": true` where the **Dark** column says yes;
- an `observing_note` on the object's card in `source-data/info_cards/en.json`, with the text in
  the **Note** column, exactly as written (other locales are filled by the release translation
  pass, not by hand).

Every id here was checked against `source-data/` on 2026-12-07: each has an `image_ref` and an
English info card. Ids are permanent, so they can be used as written.

## Columns

- **Equipment**: the least that shows the object as the note describes it. `naked_eye`,
  `binoculars` or `telescope`. Telescope objects are picked only when nothing else qualifies.
- **Interest**: 0 to 1, a hand-set "how good a sight is this". Showpieces near 1; constellations
  low (0.35–0.6) so they stay the fallback.
- **Dark**: `yes` means low surface brightness: the object is skipped when the user's sky is
  bright or the Moon is up and more than 25% lit (redesign §6.3, rule 4).
- **Note**: what the user really sees, one or two sentences, naming the equipment. No more than
  about 200 characters, so it fits the card in German.

Writing rules for any note added later: say what it looks like, not what it is; name the
equipment; never promise colour or detail that only photographs show; no exclamation marks; US
English.

## Deep-sky objects

Kind: `cluster` for types under `cluster` and for `asterism`; `galaxy_nebula` for types under
`galaxy` and `nebula`. (`types.json` holds the type tree.)

| Id | Equipment | Interest | Dark | Note |
|---|---|---|---|---|
| `dso/m45` | naked_eye | 1.0 | | A tiny, tight dipper of six or seven stars, easy to see even from town. Binoculars show dozens more, blue-white and sparkling. |
| `dso/m42` | naked_eye | 1.0 | | The middle "star" of Orion's sword looks fuzzy to the eye. Binoculars show a glowing cloud; a small telescope shows four stars at its heart, the Trapezium. |
| `dso/m31` | naked_eye | 0.95 | yes | From a dark site, a faint, elongated smudge to the eye. Binoculars show a bright core inside a long oval glow: light that left it 2.5 million years ago. |
| `dso/omega_centauri` | naked_eye | 0.95 | | The biggest globular cluster in the sky. To the eye a fuzzy star, in binoculars a large round glow, and in a telescope a mass of stars. |
| `dso/double_cluster` | binoculars | 0.9 | | Two knots of stars side by side, each about the size of the full Moon. Easy in binoculars, even from a town. |
| `dso/n47_tucanae` | naked_eye | 0.9 | | Beside the Small Magellanic Cloud, a fuzzy star to the eye. Binoculars show a bright, concentrated ball of light. |
| `dso/lmc` | naked_eye | 0.9 | | A detached piece of the Milky Way, easy to the eye from dark southern skies. Sweep it with binoculars to find clusters and glowing clouds. |
| `dso/m8` | binoculars | 0.85 | | Above the spout of Sagittarius's teapot, a hazy patch three full Moons long, with a little star cluster inside. Visible to the eye from a dark site. |
| `dso/m13` | binoculars | 0.85 | | In binoculars, a fuzzy ball like an out-of-focus star, on one side of the Keystone of Hercules. A telescope begins to break its edge into stars. |
| `dso/m44` | binoculars | 0.8 | | A faint, misty patch to the eye under dark skies. Binoculars break it into a swarm of a few dozen stars, wider than the full Moon. |
| `dso/m7` | naked_eye | 0.8 | | A bright, scattered cluster near the Scorpion's tail, easy to the eye. Binoculars show dozens of stars against the Milky Way. |
| `dso/smc` | naked_eye | 0.8 | | A small cloud of light to the eye from dark southern skies: a neighboring galaxy about 200,000 light-years away. |
| `dso/m22` | binoculars | 0.75 | | Just above the lid of Sagittarius's teapot, a bright, round glow in binoculars. A telescope resolves its edges into stars. |
| `dso/hyades` | naked_eye | 0.7 | | A V of stars that forms the face of Taurus, with orange Aldebaran at one tip. Binoculars fill with its stars. |
| `dso/coathanger` | binoculars | 0.7 | | In binoculars, an upside-down coat hanger: a straight row of six stars with a hook of four below it. |
| `dso/jewel_box` | binoculars | 0.7 | | Next to the Southern Cross, a small, bright knot of stars in binoculars. A telescope shows their colors, with one orange star among the blue-white. |
| `dso/m6` | binoculars | 0.65 | | Close to M7, a smaller cluster that binoculars show as a group of stars shaped a little like a butterfly. |
| `dso/m11` | binoculars | 0.65 | | In binoculars, a small, bright, fan-shaped glow in a rich patch of Milky Way. A telescope shows hundreds of stars, like a flight of ducks. |
| `dso/m35` | binoculars | 0.65 | | At the feet of Gemini, binoculars show a rich cluster about the size of the full Moon. |
| `dso/m81` | binoculars | 0.65 | yes | Under dark skies, binoculars show a small oval glow, with the fainter, cigar-shaped M82 in the same view: two galaxies 12 million light-years away. |
| `dso/m4` | binoculars | 0.6 | | A round, soft glow right beside red Antares, easy to find in binoculars. A telescope shows a bar of stars across its middle. |
| `dso/m17` | binoculars | 0.6 | | A bright bar of glowing gas with a hook at one end, like a swan, in binoculars from a dark site. |
| `dso/tarantula_nebula` | binoculars | 0.6 | | A fuzzy knot in the Large Magellanic Cloud, bright enough to see in binoculars though it lies in another galaxy. |
| `dso/m33` | binoculars | 0.6 | yes | A large, very faint, round glow that needs a really dark sky. Look slightly to one side of it: the edge of your vision is more sensitive. |
| `dso/coma_star_cluster` | naked_eye | 0.55 | | A loose scatter of faint stars about nine full Moons across, best under dark skies. Too big for a telescope: the eye and binoculars show it best. |
| `dso/m5` | binoculars | 0.55 | | A fuzzy star in binoculars. A telescope shows a bright core and a halo of stars. |
| `dso/m27` | binoculars | 0.55 | | In binoculars, a faint, small, slightly square glow. A telescope shows its apple-core shape: the gas shed by a dying star. |
| `dso/north_america_nebula` | binoculars | 0.55 | yes | Near Deneb, a large, very faint glow shaped like North America that needs a really dark sky. It is too big for most telescopes. |
| `dso/sculptor_galaxy` | binoculars | 0.55 | yes | Under dark skies, binoculars show a faint, elongated streak. A telescope shows a long, mottled oval. |
| `dso/m3` | binoculars | 0.5 | | Halfway between Arcturus and Cor Caroli, binoculars show a small, round, fuzzy glow. A telescope begins to break it into stars. |
| `dso/m15` | binoculars | 0.5 | | Off the nose of Pegasus, a small fuzzy star in binoculars, with a bright, concentrated core in a telescope. |
| `dso/m16` | binoculars | 0.5 | | Binoculars show a small cluster of stars wrapped in faint haze. The famous Pillars of Creation inside are for photographs, not eyepieces. |
| `dso/m2` | binoculars | 0.45 | | A fuzzy star in binoculars, in an empty part of Aquarius. A telescope shows a big, bright core. |
| `dso/m92` | binoculars | 0.45 | | Often overlooked beside M13 in Hercules: a smaller, round glow in binoculars. |
| `dso/helix_nebula` | binoculars | 0.45 | yes | One of the nearest planetary nebulae, but faint. From a dark site, binoculars show a pale round smudge about half the size of the full Moon. |
| `dso/m57` | telescope | 0.75 | | Between the two lower stars of Lyra's small parallelogram. A small telescope shows a tiny, pale smoke ring. |
| `dso/m1` | telescope | 0.6 | | Near the tip of the Bull's southern horn, a telescope shows a faint oval glow: the wreck of a star seen exploding in 1054. |
| `dso/m51` | telescope | 0.6 | yes | Near the end of the Big Dipper's handle, a telescope shows two round glows of unequal size: the galaxy and its companion. |
| `dso/m104` | telescope | 0.6 | | A telescope shows a small spindle of light and, with steady air and dark skies, a thin dark lane across it. |
| `dso/ngc_6543` | telescope | 0.5 | | A small telescope shows a tiny blue-green disk, brighter than most planetary nebulae. |
| `dso/m20` | telescope | 0.5 | yes | Just north of the Lagoon, a faint glow around a star. A telescope under dark skies shows dark lanes dividing it into three. |
| `dso/centaurus_a` | telescope | 0.5 | | A telescope shows a round glow cut across by a dark lane. From southern skies, binoculars show a faint smudge. |
| `dso/saturn_nebula` | telescope | 0.45 | | In a telescope, a small, bright, blue-green oval. Larger telescopes show the faint extensions that gave it its name. |
| `dso/m64` | telescope | 0.45 | | A telescope shows a bright oval glow; larger ones show a dark patch beside its core: the "black eye". |
| `dso/m65` | telescope | 0.45 | yes | Under Leo's hind leg, a telescope shows two faint ovals side by side, M65 and M66. |

Left out on purpose: objects no amateur can see (`dso/sgr_a_star`, `dso/cygnus_x_1`, `dso/hdf`,
`dso/ton_618`, `dso/willman_1`, `dso/v838_mon`); companions shown in another object's note
(`dso/m82`, `dso/m66`, `dso/m32`, `dso/m110`); and faint or plain objects with nothing to add
(`dso/m10`, `dso/m12`, `dso/m14`, `dso/m49`, `dso/m53`, `dso/m74`, `dso/m77`, `dso/m78`, `dso/m83`,
`dso/m87`, `dso/m94`, `dso/m97`, `dso/m101`, `dso/m106`, `dso/m109`, `dso/ngc_2903`,
`dso/blue_snowball_nebula`, `dso/ghost_of_jupiter`, `dso/exposed_cranium_nebula`). Any of these
can join later with a note.

## Stars

Kind: `star`.

| Id | Equipment | Interest | Dark | Note |
|---|---|---|---|---|
| `star/algol` | naked_eye | 0.75 | | The "Demon Star" in Perseus. Every 2 days and 21 hours it fades to a third of its brightness for a few hours, as a dimmer companion passes in front. |
| `star/betelgeuse` | naked_eye | 0.7 | | Orion's shoulder. Compare its orange-red with blue-white Rigel at the opposite corner of Orion. |
| `star/antares` | naked_eye | 0.7 | | The red heart of the Scorpion. Its name means "rival of Mars", and it can look as red as the planet. |
| `star/sirius` | naked_eye | 0.7 | | The brightest star in the night sky. Low down, it twinkles in flashes of color as the air bends its light. |
| `star/canopus` | naked_eye | 0.6 | | The second-brightest star in the night sky, a brilliant white, best seen from the southern hemisphere. |
| `star/aldebaran` | naked_eye | 0.55 | | The orange eye of Taurus, at one tip of the V-shaped Hyades. |
| `star/vega` | naked_eye | 0.55 | | A brilliant blue-white star. Binoculars show the small parallelogram of Lyra just beside it. |
| `star/arcturus` | naked_eye | 0.55 | | Follow the curve of the Big Dipper's handle: "arc to Arcturus". Its warm orange color is easy to see. |
| `star/acrux` | naked_eye | 0.55 | | The foot of the Southern Cross and its brightest star. A small telescope splits it into two. |
| `star/polaris` | naked_eye | 0.5 | | Follow the two end stars of the Big Dipper's bowl to find it. It barely moves all night while every other star circles around it. |
| `star/rigel` | naked_eye | 0.5 | | Orion's blue-white foot. Compare its color with orange-red Betelgeuse across the constellation. |
| `star/deneb` | naked_eye | 0.5 | | The tail of Cygnus and the faintest corner of the Summer Triangle, yet tens of thousands of times brighter than the Sun. It only looks faint because it is so far away. |
| `star/capella` | naked_eye | 0.45 | | A bright yellow star, the same color as the Sun, high overhead on winter evenings in the north. |
| `star/castor` | naked_eye | 0.45 | | One of Gemini's twins, beside brighter Pollux. A small telescope splits it into two close white stars. |
| `star/achernar` | naked_eye | 0.45 | | The end of the long river Eridanus, a bright blue-white star of the southern sky. |
| `star/spica` | naked_eye | 0.45 | | Follow the Big Dipper's handle to Arcturus, then "speed on to Spica", a blue-white star. |
| `star/regulus` | naked_eye | 0.45 | | The bright star at the bottom of the backward question mark that forms the Lion's head. |
| `star/altair` | naked_eye | 0.45 | | The southern corner of the Summer Triangle, with a fainter star close on each side. |
| `star/fomalhaut` | naked_eye | 0.4 | | A lone bright star low in the southern sky, with no bright neighbors, which makes it easy to recognize. |

Wanted but not in the catalog yet: Mizar and Alcor, Albireo. Both need an image and a card
(`skymap.add-object`, `skymap.celestial-image`) before they can join.

## Constellations

Kind: `constellation`. The bundled images are the IAU charts. A constellation is never picked two
nights running and at most once in seven (redesign §6.4).

| Id | Equipment | Interest | Dark | Note |
|---|---|---|---|---|
| `constellation/orion` | naked_eye | 0.6 | | Look for three stars in a short, straight row, Orion's belt, inside a large box of four bright stars. |
| `constellation/scorpius` | naked_eye | 0.6 | | A long, curving hook of stars, with red Antares at its heart and the sting at its tail. |
| `constellation/ursa_major` | naked_eye | 0.55 | | The seven stars of the Big Dipper are the easiest pattern in the northern sky. Its two end stars point to Polaris. |
| `constellation/crux` | naked_eye | 0.55 | | The Southern Cross: four bright stars in a small kite. Its long axis points toward the south pole of the sky. |
| `constellation/cassiopeia` | naked_eye | 0.5 | | A bright W or M of five stars, on the far side of Polaris from the Big Dipper. |
| `constellation/cygnus` | naked_eye | 0.5 | | A large cross of stars, the Northern Cross, flying along the Milky Way with Deneb at its tail. |
| `constellation/sagittarius` | naked_eye | 0.5 | | Look for a teapot of eight stars. The Milky Way rises from its spout like steam; the center of our galaxy lies just beyond it. |
| `constellation/taurus` | naked_eye | 0.5 | | Find the V of the Hyades with orange Aldebaran, then the Pleiades just beyond. |
| `constellation/leo` | naked_eye | 0.45 | | A backward question mark of stars marks the Lion's head, ending in bright Regulus, with a triangle of stars for its hindquarters. |
| `constellation/canis_major` | naked_eye | 0.45 | | Home of Sirius, the brightest star, with a stick-figure dog stretching below it. |
| `constellation/centaurus` | naked_eye | 0.45 | | A large southern constellation holding Alpha Centauri, the nearest star system to the Sun. It and Hadar point to the Southern Cross. |
| `constellation/carina` | naked_eye | 0.45 | | The keel of a ship, with brilliant Canopus at one end and the Milky Way at its richest along it. |
| `constellation/lyra` | naked_eye | 0.4 | | A small parallelogram of faint stars hanging from brilliant Vega. |
| `constellation/gemini` | naked_eye | 0.4 | | Two bright stars side by side, Castor and Pollux, at the heads of two long lines of stars: the twins. |
| `constellation/bootes` | naked_eye | 0.4 | | A kite of stars rising from bright orange Arcturus. |
| `constellation/perseus` | naked_eye | 0.4 | | A curving chain of stars between Cassiopeia and the Pleiades, home of the Double Cluster and Algol. |
| `constellation/andromeda` | naked_eye | 0.4 | | Two lines of stars spreading from one corner of the Great Square of Pegasus. Use them to find the Andromeda Galaxy. |
| `constellation/pegasus` | naked_eye | 0.4 | | The Great Square: four stars marking a big, almost empty square of sky. |
| `constellation/hercules` | naked_eye | 0.4 | | Look for the Keystone, a lopsided square of four modest stars between Vega and Arcturus. |
| `constellation/ursa_minor` | naked_eye | 0.35 | | The Little Dipper, with Polaris at the end of its handle. Most of its stars are faint, so it needs a darker sky. |
| `constellation/auriga` | naked_eye | 0.35 | | A pentagon of stars topped by bright yellow Capella. |
| `constellation/corona_borealis` | naked_eye | 0.35 | | A small, neat semicircle of stars like a crown, between Arcturus and Vega. |
| `constellation/aquila` | naked_eye | 0.35 | | An eagle in flight across the Milky Way, with bright Altair between two fainter stars. |

Every shower radiant's constellation (from each `shower/*` entry's `see_also`) is here except
Aquarius, Draco, Puppis and Vela. They join only if the simulation shows the shower-radiant
reason is missed.

## Counts

45 deep-sky objects (10 telescope), 19 stars, 23 constellations: 87 in all, 77 of them naked eye
or binoculars.

## Fact checks before merging

The notes were drafted from general astronomy knowledge, not checked against a source line by
line. Before W6 merges, the maintainer reads every note. The figures most worth checking:
the M31 and M81 distances, the Algol cycle (2 d 20 h 49 m, rounded to "2 days and 21 hours"),
Deneb's luminosity, the SMC distance, and the size comparisons with the full Moon.
