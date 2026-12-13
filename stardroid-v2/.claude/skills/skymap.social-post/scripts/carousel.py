#!/usr/bin/env python3
"""Build a photo carousel for Instagram (1080x1350) and TikTok (1080x1920) from a JSON spec.

Usage: carousel.py spec.json

Spec (paths are relative to the spec file; ~ is expanded):
  {"out": "~/Downloads/geminids-carousel-en",
   "slides": [
     {"type": "cover", "image": "radiant.png", "focus": 0.7, "tag": "THE GEMINIDS PEAK TONIGHT",
      "headline": "Up to 150 shooting stars an hour", "hint": "Swipe →"},
     {"type": "card", "heading": "...", "body": "...", "image": "tonight.png", "footnote": "..."},
     {"type": "steps", "heading": "...", "steps": [["Title", "Detail"], ...]},
     {"type": "photo", "image": "radiant-close.png", "heading": "...", "body": "...", "pill": "..."},
     {"type": "brand", "image": "og.png", "heading": "Get Sky Map", "caption": "..."}]}

`focus` on a cover is where the subject sits vertically in the image (0 = top, 1 = bottom), so
the crop keeps it clear of the text block. TikTok's UI covers the bottom ~20% of the frame, so
its slides keep that area empty.

Needs Pillow and the macOS Arial fonts (set FONT_DIR to use others).
"""
import json
import os
import sys
from PIL import Image, ImageDraw, ImageFont

W = 1080
BG, YEL, WHITE, MUTED = (11, 16, 32), (245, 197, 66), (245, 247, 252), (165, 175, 200)
FONT_DIR = os.environ.get("FONT_DIR", "/System/Library/Fonts/Supplemental/")


def font(size, bold=False):
    return ImageFont.truetype(os.path.join(FONT_DIR, "Arial Bold.ttf" if bold else "Arial.ttf"), size)


def wrap(d, text, fnt, maxw):
    lines, cur = [], ""
    for word in text.split():
        t = (cur + " " + word).strip()
        if d.textlength(t, font=fnt) <= maxw:
            cur = t
        else:
            lines.append(cur)
            cur = word
    return lines + ([cur] if cur else [])


def line_h(fnt):
    return int(fnt.size * 1.18)


def block_h(d, text, fnt, maxw):
    return len(wrap(d, text, fnt, maxw)) * line_h(fnt)


def draw_block(d, x, y, text, fnt, fill, maxw):
    for ln in wrap(d, text, fnt, maxw):
        d.text((x, y), ln, font=fnt, fill=fill)
        y += line_h(fnt)
    return y


def rounded(img, r):
    m = Image.new("L", img.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, *img.size), r, fill=255)
    out = img.convert("RGBA")
    out.putalpha(m)
    return out


def paste_rounded(im, pic, xy, r):
    rp = rounded(pic, r)
    im.paste(rp, xy, rp)


def cover_fit(img, w, h):
    s = max(w / img.width, h / img.height)
    img = img.resize((round(img.width * s), round(img.height * s)), Image.LANCZOS)
    left, top = (img.width - w) // 2, (img.height - h) // 2
    return img.crop((left, top, left + w, top + h))


def safe_area(H, tiktok):
    return (190, H - 380) if tiktok else (90, H - 90)


def new_slide(H):
    im = Image.new("RGB", (W, H), BG)
    return im, ImageDraw.Draw(im)


def cover(s, H, tiktok, load):
    _, bot = safe_area(H, tiktok)
    hf, tf, sf = font(96, True), font(40, True), font(40)
    probe = ImageDraw.Draw(Image.new("RGB", (W, 10)))
    head = s["headline"]
    total = 40 + 28 + block_h(probe, head, hf, W - 160) + 36 + 40
    ty = bot - total
    img_h = ty + 40
    src = load(s["image"]).convert("RGB")
    full = src.resize((W, round(src.height * W / src.width)), Image.LANCZOS)
    subject_y = s.get("focus", 0.7) * full.height
    t = int(max(0, min(full.height - img_h, subject_y - 0.52 * img_h)))
    base = Image.new("RGBA", (W, H), BG + (255,))
    base.paste(full.crop((0, t, W, t + img_h)).convert("RGBA"), (0, 0))
    grad = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grad)
    fade = 220
    for y in range(img_h - fade, img_h + 1):
        a = int(255 * ((y - (img_h - fade)) / fade) ** 1.3)
        gd.line((0, y, W, y), fill=BG + (min(a, 255),))
    im = Image.alpha_composite(base, grad)
    d = ImageDraw.Draw(im)
    d.text((80, ty), s["tag"], font=tf, fill=YEL)
    y = draw_block(d, 80, ty + 68, head, hf, WHITE, W - 160)
    if s.get("hint"):
        d.text((80, y + 36), s["hint"], font=sf, fill=MUTED)
    return im.convert("RGB")


def card(s, H, tiktok, load):
    im, d = new_slide(H)
    top, bot = safe_area(H, tiktok)
    hf, bf, nf = font(80, True), font(46), font(32)
    pic = load(s["image"]).convert("RGB")
    pic = pic.resize((960, round(pic.height * 960 / pic.width)), Image.LANCZOS)
    note = 24 + 32 if s.get("footnote") else 0
    total = (block_h(d, s["heading"], hf, W - 160) + 30 + block_h(d, s["body"], bf, W - 160)
             + 60 + pic.height + note)
    y = top + (bot - top - total) // 2
    y = draw_block(d, 80, y, s["heading"], hf, WHITE, W - 160) + 30
    y = draw_block(d, 80, y, s["body"], bf, MUTED, W - 160) + 60
    paste_rounded(im, pic, (60, y), 36)
    if s.get("footnote"):
        d.text((80, y + pic.height + 24), s["footnote"], font=nf, fill=MUTED)
    return im


def steps(s, H, tiktok, load):
    im, d = new_slide(H)
    top, bot = safe_area(H, tiktok)
    hf, sf, bf = font(92, True), font(56, True), font(40)
    gap, headgap = 90, 80

    def step_h(st):
        return line_h(sf) + 12 + block_h(d, st[1], bf, W - 300)

    total = (line_h(hf) + headgap + sum(step_h(st) for st in s["steps"])
             + gap * (len(s["steps"]) - 1))
    y = top + (bot - top - total) // 2
    d.text((80, y), s["heading"], font=hf, fill=WHITE)
    y += line_h(hf) + headgap
    for i, st in enumerate(s["steps"], 1):
        d.ellipse((80, y, 180, y + 100), fill=YEL)
        nw = d.textlength(str(i), font=sf)
        d.text((130 - nw / 2, y + 50 - sf.size * 0.56), str(i), font=sf, fill=BG)
        d.text((220, y - 2), st[0], font=sf, fill=WHITE)
        draw_block(d, 220, y + line_h(sf) + 12, st[1], bf, MUTED, W - 300)
        y += step_h(st) + gap
    return im


def photo(s, H, tiktok, load):
    im, d = new_slide(H)
    top, bot = safe_area(H, tiktok)
    hf, bf, pf = font(72, True), font(44), font(46, True)
    ph = 760
    pic = cover_fit(load(s["image"]).convert("RGB"), 960, ph)
    pill_h = 110 if s.get("pill") else 0
    total = (ph + 50 + block_h(d, s["heading"], hf, W - 160) + 24
             + block_h(d, s["body"], bf, W - 160) + (50 + pill_h if pill_h else 0))
    y = top + (bot - top - total) // 2
    paste_rounded(im, pic, (60, y), 36)
    y += ph + 50
    y = draw_block(d, 80, y, s["heading"], hf, WHITE, W - 160) + 24
    y = draw_block(d, 80, y, s["body"], bf, MUTED, W - 160) + 50
    if pill_h:
        pw = int(d.textlength(s["pill"], font=pf)) + 90
        d.rounded_rectangle((80, y, 80 + pw, y + pill_h), 55, fill=YEL)
        d.text((125, y + pill_h / 2 - pf.size * 0.58), s["pill"], font=pf, fill=BG)
    return im


def brand(s, H, tiktok, load):
    im, d = new_slide(H)
    top, bot = safe_area(H, tiktok)
    hf, cf = font(80, True), font(42)
    pic = load(s["image"]).convert("RGB")
    pic = pic.resize((1000, round(pic.height * 1000 / pic.width)), Image.LANCZOS)
    cap = s.get("caption", "")
    total = line_h(hf) + 50 + pic.height + (50 + line_h(cf) if cap else 0)
    y = top + (bot - top - total) // 2
    d.text((80, y), s["heading"], font=hf, fill=WHITE)
    y += line_h(hf) + 50
    paste_rounded(im, pic, ((W - 1000) // 2, y), 32)
    if cap:
        d.text((80, y + pic.height + 50), cap, font=cf, fill=MUTED)
    return im


BUILDERS = {"cover": cover, "card": card, "steps": steps, "photo": photo, "brand": brand}


def main(spec_path):
    spec_path = os.path.abspath(os.path.expanduser(spec_path))
    base = os.path.dirname(spec_path)
    spec = json.load(open(spec_path))

    def load(p):
        p = os.path.expanduser(p)
        return Image.open(p if os.path.isabs(p) else os.path.join(base, p))

    out = os.path.expanduser(spec["out"])
    for name, H, tiktok in (("instagram", 1350, False), ("tiktok", 1920, True)):
        os.makedirs(os.path.join(out, name), exist_ok=True)
        for i, s in enumerate(spec["slides"], 1):
            BUILDERS[s["type"]](s, H, tiktok, load).save(
                os.path.join(out, name, f"slide-{i}.png"))
    print(f"wrote {len(spec['slides'])} slides x 2 sizes to {out}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
