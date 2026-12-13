#!/usr/bin/env python3
"""Sunset, darkness and Moon times for the evening of a date at a place.

Usage: sky_times.py --lat 19.43 --lon -99.13 --tz America/Mexico_City --date 2026-12-13 [--name CDMX]

Times are local, for the night starting on --date (local noon to the next noon). "Dark" is
astronomical twilight (Sun 18 degrees below the horizon). The app's Tonight card calls the sky
dark once the Sun is 12 degrees down, so that row is shown too: quote that one next to a
screenshot of the card. Needs `pip install ephem`.
"""
import argparse
import datetime as dt
from zoneinfo import ZoneInfo

import ephem


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--lat", type=float, required=True)
    ap.add_argument("--lon", type=float, required=True)
    ap.add_argument("--tz", required=True, help="IANA zone, e.g. Europe/London")
    ap.add_argument("--date", required=True, help="YYYY-MM-DD, the evening the night starts")
    ap.add_argument("--name", default="")
    a = ap.parse_args()

    tz = ZoneInfo(a.tz)
    noon = dt.datetime.combine(dt.date.fromisoformat(a.date), dt.time(12), tzinfo=tz)
    start = noon.astimezone(dt.timezone.utc).replace(tzinfo=None)

    def local(d):
        return ephem.Date(d).datetime().replace(tzinfo=dt.timezone.utc).astimezone(tz)

    def hm(d):
        return local(d).strftime("%a %H:%M")

    o = ephem.Observer()
    o.lat, o.lon, o.pressure = str(a.lat), str(a.lon), 0
    sun, moon = ephem.Sun(), ephem.Moon()

    def event(kind, body, horizon, center=False):
        o.horizon, o.date = horizon, start
        return getattr(o, kind)(body, use_center=center) if center else getattr(o, kind)(body)

    app_dark_from = event("next_setting", sun, "-12", True)
    dark_from = event("next_setting", sun, "-18", True)
    o.date = dark_from
    dark_to = o.next_rising(sun, use_center=True)
    o.date = start + dt.timedelta(hours=10)
    moon.compute(o)
    rows = [
        ("Sunset", hm(event("next_setting", sun, "0"))),
        ("Dark (app, -12)", hm(app_dark_from)),
        ("Dark from (-18)", hm(dark_from)),
        ("Dark until (-18)", hm(dark_to)),
        ("Moonrise", hm(event("next_rising", moon, "0"))),
        ("Moonset", hm(event("next_setting", moon, "0"))),
        ("Moon lit (22:00)", f"{moon.phase:.0f}%"),
    ]
    print(f"{a.name or a.tz} - night of {a.date} ({a.tz})")
    for k, v in rows:
        print(f"  {k:<18}{v}")


if __name__ == "__main__":
    main()
