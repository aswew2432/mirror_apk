#!/usr/bin/env python3
"""
Generates high-DPI Material 3 (Google Play / Material You) screenshots and device showcase mockups
for MirrorStore's README, GitHub Pages landing site, and GitHub Release assets.
"""

import os
from PIL import Image, ImageDraw, ImageFont

OUT_DIR = "docs/assets"
os.makedirs(OUT_DIR, exist_ok=True)

FONT_REG = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def fnt(size: int, bold: bool = False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT_REG, size)


# 2x supersampling for crisp anti-aliased UI cards & rounded icons
SCALE = 2
W, H = 540 * SCALE, 1170 * SCALE  # 1080 x 2340 FHD+ Android 16 viewport


def rr(draw: ImageDraw.ImageDraw, box, radius, fill=None, outline=None, width=1):
    draw.rounded_rectangle(box, radius=radius * SCALE, fill=fill, outline=outline, width=width * SCALE)


def draw_status_and_gesture_bar(draw, dark=False):
    fg = (227, 227, 227) if dark else (31, 31, 31)
    # Time + status icons
    draw.text((28 * SCALE, 14 * SCALE), "12:30", font=fnt(14 * SCALE, True), fill=fg)
    # Camera punch-hole
    cx = W // 2
    draw.ellipse((cx - 11 * SCALE, 12 * SCALE, cx + 11 * SCALE, 34 * SCALE), fill=(18, 18, 20))
    # Right status indicators (Wi-Fi + 5G + Battery pill)
    draw.text((438 * SCALE, 14 * SCALE), "5G  100%", font=fnt(12 * SCALE, True), fill=fg)
    # Android 16 edge-to-edge gesture pill at bottom
    pill_color = (160, 164, 172) if dark else (110, 114, 120)
    rr(draw, (205 * SCALE, 1152 * SCALE, 335 * SCALE, 1157 * SCALE), 3, fill=pill_color)


def draw_magnifier(draw: ImageDraw.ImageDraw, cx: int, cy: int, r: int, color, width: int = 4):
    draw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=color, width=width)
    offset = int(r * 0.72)
    draw.line((cx + offset, cy + offset, cx + r + 8, cy + r + 8), fill=color, width=width)


def draw_bottom_nav(draw, active_idx=0, dark=False):
    nav_bg = (28, 30, 36) if dark else (238, 243, 252)
    pill_bg = (8, 66, 160) if dark else (211, 227, 253)
    fg_active = (211, 227, 253) if dark else (4, 30, 73)
    fg_muted = (180, 184, 192) if dark else (68, 71, 70)

    y0 = 1072 * SCALE
    draw.rectangle((0, y0, W, H), fill=nav_bg)
    tabs = [("Apps", "▪▪"), ("Games", "◈"), ("Search", "SEARCH_ICON"), ("Library", "▤")]
    col_w = W // 4
    for i, (label, glyph) in enumerate(tabs):
        cx = i * col_w + col_w // 2
        if i == active_idx:
            rr(draw, (cx - 32 * SCALE, y0 + 12 * SCALE, cx + 32 * SCALE, y0 + 44 * SCALE), 16, fill=pill_bg)
        color = fg_active if i == active_idx else fg_muted
        if glyph == "SEARCH_ICON":
            draw_magnifier(draw, cx - 2 * SCALE, y0 + 26 * SCALE, 7 * SCALE, color, width=2 * SCALE)
        else:
            draw.text((cx, y0 + 27 * SCALE), glyph, font=fnt(17 * SCALE, True), fill=color, anchor="mm")
        draw.text((cx, y0 + 58 * SCALE), label, font=fnt(12 * SCALE, i == active_idx), fill=color, anchor="mm")


def draw_app_icon(draw, x, y, size, letter, c1, c2=None):
    rr(draw, (x * SCALE, y * SCALE, (x + size) * SCALE, (y + size) * SCALE), int(size * 0.24), fill=c1)
    if c2:
        rr(
            draw,
            ((x + size * 0.14) * SCALE, (y + size * 0.14) * SCALE, (x + size * 0.86) * SCALE, (y + size * 0.86) * SCALE),
            int(size * 0.18),
            fill=c2,
        )
    draw.text(
        ((x + size / 2) * SCALE, (y + size / 2) * SCALE),
        letter,
        font=fnt(int(size * 0.44) * SCALE, True),
        fill=(255, 255, 255),
        anchor="mm",
    )


def render_home_screen():
    img = Image.new("RGB", (W, H), (248, 250, 253))
    d = ImageDraw.Draw(img)

    # Top Google Play Pill Search Bar
    rr(d, (20 * SCALE, 48 * SCALE, 520 * SCALE, 102 * SCALE), 27, fill=(231, 237, 248))
    draw_magnifier(d, 46 * SCALE, 74 * SCALE, 7 * SCALE, (68, 71, 70), width=2 * SCALE)
    d.text((66 * SCALE, 75 * SCALE), "Search apps & games on APKMirror", font=fnt(15 * SCALE), fill=(68, 71, 70), anchor="lm")
    # Avatar M badge
    d.ellipse((476 * SCALE, 58 * SCALE, 510 * SCALE, 92 * SCALE), fill=(211, 227, 253))
    d.text((493 * SCALE, 75 * SCALE), "M", font=fnt(15 * SCALE, True), fill=(4, 30, 73), anchor="mm")

    # Category filter chips
    chips = [("For you", True), ("Top charts", False), ("Categories", False), ("New", False)]
    cx = 20
    for title, selected in chips:
        tw = len(title) * 9 + 34
        if selected:
            rr(d, (cx * SCALE, 118 * SCALE, (cx + tw) * SCALE, 154 * SCALE), 12, fill=(211, 227, 253))
            d.text(((cx + tw / 2) * SCALE, 136 * SCALE), "✓ " + title, font=fnt(13 * SCALE, True), fill=(4, 30, 73), anchor="mm")
        else:
            rr(d, (cx * SCALE, 118 * SCALE, (cx + tw) * SCALE, 154 * SCALE), 12, fill=(248, 250, 253), outline=(196, 199, 197))
            d.text(((cx + tw / 2) * SCALE, 136 * SCALE), title, font=fnt(13 * SCALE), fill=(68, 71, 70), anchor="mm")
        cx += tw + 10

    # Featured Banner Card
    rr(d, (20 * SCALE, 172 * SCALE, 520 * SCALE, 304 * SCALE), 24, fill=(11, 87, 208))
    rr(d, (350 * SCALE, 188 * SCALE, 504 * SCALE, 288 * SCALE), 20, fill=(26, 115, 232))
    d.text((427 * SCALE, 238 * SCALE), "APK\n+APKM", font=fnt(22 * SCALE, True), fill=(211, 227, 253), anchor="mm")
    d.text((42 * SCALE, 202 * SCALE), "MATERIAL YOU • ANDROID 16", font=fnt(11 * SCALE, True), fill=(168, 199, 250))
    d.text((42 * SCALE, 226 * SCALE), "Verified APKMirror\nPackage Installer", font=fnt(22 * SCALE, True), fill=(255, 255, 255))
    d.text((42 * SCALE, 280 * SCALE), "SHA-256 & Signing Cert Checked", font=fnt(12 * SCALE), fill=(211, 227, 253))

    # Section 1: Trending Now Carousel
    d.text((22 * SCALE, 332 * SCALE), "Trending now", font=fnt(19 * SCALE, True), fill=(24, 26, 30))
    d.text((512 * SCALE, 332 * SCALE), "→", font=fnt(19 * SCALE, True), fill=(68, 71, 70), anchor="ra")

    trending = [
        ("Firefox Browser", "4.7 ★ • 98 MB", "F", (255, 113, 57), (230, 74, 25)),
        ("Signal Private", "4.8 ★ • 79 MB", "S", (44, 107, 237), (29, 78, 216)),
        ("VLC Android", "4.6 ★ • 46 MB", "V", (255, 136, 0), (234, 88, 12)),
        ("Bitwarden", "4.8 ★ • 34 MB", "B", (23, 93, 220), (30, 64, 175)),
    ]
    x = 22
    for name, meta, ch, c1, c2 in trending:
        draw_app_icon(d, x, 366, 104, ch, c1, c2)
        d.text((x * SCALE, 480 * SCALE), name, font=fnt(13 * SCALE, True), fill=(31, 31, 31))
        d.text((x * SCALE, 500 * SCALE), meta, font=fnt(11 * SCALE), fill=(95, 99, 104))
        x += 124

    # Section 2: Recently Updated Carousel
    d.text((22 * SCALE, 540 * SCALE), "Recently updated", font=fnt(19 * SCALE, True), fill=(24, 26, 30))
    d.text((512 * SCALE, 540 * SCALE), "→", font=fnt(19 * SCALE, True), fill=(68, 71, 70), anchor="ra")

    recent = [
        ("Telegram", "4.5 ★ • 68 MB", "T", (36, 161, 222), None),
        ("Obsidian Notes", "4.7 ★ • 29 MB", "O", (124, 58, 237), None),
        ("Proton VPN", "4.7 ★ • 54 MB", "P", (109, 74, 255), None),
        ("Thunderbird", "4.6 ★ • 22 MB", "M", (10, 132, 255), None),
    ]
    x = 22
    for name, meta, ch, c1, c2 in recent:
        draw_app_icon(d, x, 574, 104, ch, c1, c2)
        d.text((x * SCALE, 688 * SCALE), name, font=fnt(13 * SCALE, True), fill=(31, 31, 31))
        d.text((x * SCALE, 708 * SCALE), meta, font=fnt(11 * SCALE), fill=(95, 99, 104))
        x += 124

    # Section 3: Top Free Ranked Rows
    d.text((22 * SCALE, 750 * SCALE), "Top free apps", font=fnt(19 * SCALE, True), fill=(24, 26, 30))
    ranked = [
        ("1", "Signal Private Messenger", "Signal Foundation • v7.36.4 • arm64-v8a", "4.8 ★  •  79.2 MB  •  APK", "S", (44, 107, 237)),
        ("2", "Firefox Fast & Private Browser", "Mozilla • v136.0.2 • arm64-v8a", "4.7 ★  •  98.4 MB  •  APKM Bundle", "F", (255, 113, 57)),
        ("3", "Bitwarden Password Manager", "Bitwarden Inc. • v2026.2.1 • Universal", "4.8 ★  •  34.1 MB  •  APK", "B", (23, 93, 220)),
    ]
    ry = 788
    for rank, title, sub, stats, ch, col in ranked:
        d.text((28 * SCALE, (ry + 28) * SCALE), rank, font=fnt(16 * SCALE, True), fill=(95, 99, 104), anchor="lm")
        draw_app_icon(d, 56, ry, 60, ch, col)
        d.text((132 * SCALE, (ry + 6) * SCALE), title, font=fnt(15 * SCALE, True), fill=(24, 26, 30))
        d.text((132 * SCALE, (ry + 28) * SCALE), sub, font=fnt(12 * SCALE), fill=(95, 99, 104))
        d.text((132 * SCALE, (ry + 46) * SCALE), stats, font=fnt(11 * SCALE, True), fill=(11, 87, 208))
        ry += 88

    draw_bottom_nav(d, active_idx=0, dark=False)
    draw_status_and_gesture_bar(d, dark=False)
    out = img.resize((W // SCALE, H // SCALE), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "screenshot_home_light.png"), optimize=True)
    return out


def render_detail_screen():
    img = Image.new("RGB", (W, H), (248, 250, 253))
    d = ImageDraw.Draw(img)

    # Top bar
    d.text((26 * SCALE, 66 * SCALE), "←", font=fnt(22 * SCALE, True), fill=(31, 31, 31))
    d.text((494 * SCALE, 66 * SCALE), "♥", font=fnt(20 * SCALE, True), fill=(11, 87, 208))

    # App Header
    draw_app_icon(d, 24, 108, 88, "F", (255, 113, 57), (230, 74, 25))
    d.text((128 * SCALE, 112 * SCALE), "Firefox Fast & Private\nBrowser", font=fnt(21 * SCALE, True), fill=(24, 26, 30))
    d.text((128 * SCALE, 168 * SCALE), "Mozilla", font=fnt(15 * SCALE, True), fill=(11, 87, 208))
    d.text((128 * SCALE, 190 * SCALE), "org.mozilla.firefox • APKMirror Verified", font=fnt(11 * SCALE), fill=(95, 99, 104))

    # Metrics Pill Bar
    rr(d, (20 * SCALE, 220 * SCALE, 520 * SCALE, 286 * SCALE), 18, fill=(236, 241, 250))
    metrics = [
        ("4.7 ★", "42.8K checks"),
        ("98.4 MB", "APKM / APK"),
        ("v136.0.2", "arm64-v8a"),
        ("100M+", "Downloads"),
    ]
    mw = 500 // 4
    for i, (top, bot) in enumerate(metrics):
        cx = (20 + i * mw + mw // 2) * SCALE
        d.text((cx, 243 * SCALE), top, font=fnt(15 * SCALE, True), fill=(24, 26, 30), anchor="mm")
        d.text((cx, 266 * SCALE), bot, font=fnt(11 * SCALE), fill=(95, 99, 104), anchor="mm")

    # Install + Variants Buttons
    rr(d, (20 * SCALE, 304 * SCALE, 382 * SCALE, 356 * SCALE), 26, fill=(11, 87, 208))
    d.text((201 * SCALE, 330 * SCALE), "Install (arm64-v8a)", font=fnt(15 * SCALE, True), fill=(255, 255, 255), anchor="mm")
    rr(d, (394 * SCALE, 304 * SCALE, 520 * SCALE, 356 * SCALE), 26, fill=(211, 227, 253))
    d.text((457 * SCALE, 330 * SCALE), "Variants (4)", font=fnt(13 * SCALE, True), fill=(4, 30, 73), anchor="mm")

    # Signature Verified Banner
    rr(d, (20 * SCALE, 372 * SCALE, 520 * SCALE, 430 * SCALE), 16, fill=(196, 238, 208))
    d.text((38 * SCALE, 392 * SCALE), "✓  SHA-256 & APK Signature Verified", font=fnt(13 * SCALE, True), fill=(10, 68, 32))
    d.text((38 * SCALE, 412 * SCALE), "Cert SHA-256: a1b2c3d4e5f60718293a4b5c… matches installed key", font=fnt(11 * SCALE), fill=(20, 92, 46))

    # Screenshots Carousel
    d.text((22 * SCALE, 450 * SCALE), "Screenshots", font=fnt(18 * SCALE, True), fill=(24, 26, 30))
    shots = [
        ("Enhanced\nTracking\nProtection", (11, 87, 208)),
        ("GeckoView\n136 Engine\nSpeed", (88, 56, 180)),
        ("Material You\nTab Groups\n& Add-ons", (210, 78, 36)),
    ]
    sx = 20
    for label, col in shots:
        rr(d, (sx * SCALE, 480 * SCALE, (sx + 156) * SCALE, 678 * SCALE), 18, fill=col)
        rr(d, ((sx + 12) * SCALE, 496 * SCALE, (sx + 144) * SCALE, 536 * SCALE), 10, fill=(255, 255, 255))
        d.text(((sx + 20) * SCALE, 516 * SCALE), "https://mozilla.org", font=fnt(10 * SCALE, True), fill=col, anchor="lm")
        d.text(((sx + 16) * SCALE, 590 * SCALE), label, font=fnt(15 * SCALE, True), fill=(255, 255, 255))
        sx += 168

    # What's New Card
    rr(d, (20 * SCALE, 698 * SCALE, 520 * SCALE, 796 * SCALE), 16, fill=(236, 241, 250))
    d.text((36 * SCALE, 714 * SCALE), "What's new in v136.0.2", font=fnt(15 * SCALE, True), fill=(24, 26, 30))
    d.text(
        (36 * SCALE, 740 * SCALE),
        "• WebGPU shader caching & Android 16 predictive back support\n• Split APKM & standalone arm64-v8a builds verified",
        font=fnt(12 * SCALE),
        fill=(68, 71, 70),
    )

    # Version History Picker
    d.text((22 * SCALE, 818 * SCALE), "Version history (pick older version)", font=fnt(17 * SCALE, True), fill=(24, 26, 30))
    versions = [
        ("v136.0.2", "Stable • Android 8.0+ • 4 variants", False, True),
        ("v137.0b2", "BETA • Android 10.0+ • 2 variants", True, False),
        ("v135.0.1", "2 weeks ago • Android 8.0+ • 4 variants", False, False),
    ]
    vy = 852
    for ver, meta, is_beta, selected in versions:
        bg = (211, 227, 253) if selected else (238, 242, 249)
        rr(d, (20 * SCALE, vy * SCALE, 520 * SCALE, (vy + 64) * SCALE), 14, fill=bg)
        d.text((36 * SCALE, (vy + 14) * SCALE), ver, font=fnt(15 * SCALE, True), fill=(24, 26, 30))
        if is_beta:
            rr(d, (124 * SCALE, (vy + 12) * SCALE, 174 * SCALE, (vy + 32) * SCALE), 8, fill=(103, 80, 164))
            d.text((149 * SCALE, (vy + 22) * SCALE), "BETA", font=fnt(10 * SCALE, True), fill=(255, 255, 255), anchor="mm")
        d.text((36 * SCALE, (vy + 38) * SCALE), meta, font=fnt(12 * SCALE), fill=(68, 71, 70))
        d.text((500 * SCALE, (vy + 32) * SCALE), "Select", font=fnt(13 * SCALE, True), fill=(11, 87, 208), anchor="rm")
        vy += 74

    draw_status_and_gesture_bar(d, dark=False)
    out = img.resize((W // SCALE, H // SCALE), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "screenshot_detail_light.png"), optimize=True)
    return out


def render_library_installer_dark():
    img = Image.new("RGB", (W, H), (19, 19, 20))
    d = ImageDraw.Draw(img)

    # Header
    d.text((24 * SCALE, 62 * SCALE), "Library", font=fnt(25 * SCALE, True), fill=(227, 227, 227))
    rr(d, (356 * SCALE, 54 * SCALE, 520 * SCALE, 96 * SCALE), 21, fill=(8, 66, 160))
    d.text((438 * SCALE, 75 * SCALE), "↻ Check updates", font=fnt(13 * SCALE, True), fill=(211, 227, 253), anchor="mm")

    # Tabs
    tabs = ["Updates (2)", "Downloads (2)", "Installed", "Favorites"]
    tw = W // 4
    for i, t in enumerate(tabs):
        cx = i * tw + tw // 2
        sel = i in (0, 1) and i == 1
        col = (168, 199, 250) if sel else (160, 164, 172)
        d.text((cx, 128 * SCALE), t, font=fnt(13 * SCALE, sel), fill=col, anchor="mm")
        if sel:
            rr(d, (cx - 44 * SCALE, 144 * SCALE, cx + 44 * SCALE, 148 * SCALE), 2, fill=(168, 199, 250))
    d.line((0, 149 * SCALE, W, 149 * SCALE), fill=(48, 50, 56), width=2)

    # Active Download Card 1 (Split APKM Session Installing)
    rr(d, (20 * SCALE, 172 * SCALE, 520 * SCALE, 336 * SCALE), 20, fill=(32, 34, 40))
    draw_app_icon(d, 36, 190, 56, "F", (255, 113, 57))
    d.text((108 * SCALE, 194 * SCALE), "Firefox Browser • v136.0.2", font=fnt(15 * SCALE, True), fill=(235, 237, 242))
    d.text((108 * SCALE, 218 * SCALE), "APKM Split Bundle • arm64-v8a • 74.2 / 98.4 MB", font=fnt(12 * SCALE), fill=(176, 180, 188))
    # Progress bar
    rr(d, (36 * SCALE, 260 * SCALE, 504 * SCALE, 270 * SCALE), 5, fill=(56, 60, 68))
    rr(d, (36 * SCALE, 260 * SCALE, 392 * SCALE, 270 * SCALE), 5, fill=(168, 199, 250))
    d.text((36 * SCALE, 294 * SCALE), "DOWNLOADING • 75% • Wi-Fi Verified", font=fnt(12 * SCALE, True), fill=(168, 199, 250))
    rr(d, (356 * SCALE, 284 * SCALE, 426 * SCALE, 318 * SCALE), 16, outline=(120, 126, 138))
    d.text((391 * SCALE, 301 * SCALE), "Pause", font=fnt(12 * SCALE, True), fill=(227, 227, 227), anchor="mm")
    d.text((468 * SCALE, 301 * SCALE), "Cancel", font=fnt(12 * SCALE, True), fill=(255, 180, 171), anchor="mm")

    # Active Download Card 2 (PackageInstaller Session Verification Complete)
    rr(d, (20 * SCALE, 354 * SCALE, 520 * SCALE, 502 * SCALE), 20, fill=(32, 34, 40))
    draw_app_icon(d, 36, 372, 56, "S", (44, 107, 237))
    d.text((108 * SCALE, 376 * SCALE), "Signal Private Messenger • v7.36.4", font=fnt(15 * SCALE, True), fill=(235, 237, 242))
    d.text((108 * SCALE, 400 * SCALE), "PackageInstaller Session #4092 • Unattended Update", font=fnt(12 * SCALE), fill=(109, 213, 140))
    rr(d, (36 * SCALE, 442 * SCALE, 504 * SCALE, 484 * SCALE), 12, fill=(15, 82, 35))
    d.text(
        (52 * SCALE, 463 * SCALE),
        "✓ SHA-256 & Signing Certificate Verified — Installing Splits…",
        font=fnt(12 * SCALE, True),
        fill=(196, 238, 208),
        anchor="lm",
    )

    # Available Updates Subheader
    d.text((24 * SCALE, 532 * SCALE), "Pending Updates (Android 12+ Silent Ready)", font=fnt(16 * SCALE, True), fill=(227, 227, 227))
    updates = [
        ("VLC for Android", "3.6.2 → 3.6.3 • 46.8 MB • arm64-v8a", "V", (255, 136, 0)),
        ("Bitwarden Password Manager", "2026.1.0 → 2026.2.1 • 34.1 MB • APK", "B", (23, 93, 220)),
        ("Proton VPN: Fast & Secure", "5.9.42 → 5.9.48 • 54.0 MB • APKM", "P", (109, 74, 255)),
    ]
    uy = 568
    for name, sub, ch, col in updates:
        rr(d, (20 * SCALE, uy * SCALE, 520 * SCALE, (uy + 86) * SCALE), 18, fill=(32, 34, 40))
        draw_app_icon(d, 36, uy + 15, 56, ch, col)
        d.text((108 * SCALE, (uy + 22) * SCALE), name, font=fnt(14 * SCALE, True), fill=(235, 237, 242))
        d.text((108 * SCALE, (uy + 46) * SCALE), sub, font=fnt(11 * SCALE), fill=(168, 199, 250))
        rr(d, (414 * SCALE, (uy + 24) * SCALE, 504 * SCALE, (uy + 62) * SCALE), 19, fill=(168, 199, 250))
        d.text((459 * SCALE, (uy + 43) * SCALE), "Update", font=fnt(13 * SCALE, True), fill=(6, 46, 111), anchor="mm")
        uy += 100

    # Shizuku / PackageInstaller Status Footer Chip
    rr(d, (20 * SCALE, 882 * SCALE, 520 * SCALE, 956 * SCALE), 16, fill=(25, 32, 48), outline=(56, 82, 130))
    d.text((38 * SCALE, 902 * SCALE), "Installer Engine: Standard PackageInstaller Session API", font=fnt(13 * SCALE, True), fill=(168, 199, 250))
    d.text((38 * SCALE, 926 * SCALE), "Supports monolithic APK + multi-split APKM / XAPK bundles", font=fnt(11 * SCALE), fill=(180, 186, 198))

    draw_bottom_nav(d, active_idx=3, dark=True)
    draw_status_and_gesture_bar(d, dark=True)
    out = img.resize((W // SCALE, H // SCALE), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "screenshot_library_dark.png"), optimize=True)
    return out


def render_settings_dark():
    img = Image.new("RGB", (W, H), (0, 0, 0))  # AMOLED Pure Black mode showcase
    d = ImageDraw.Draw(img)

    d.text((26 * SCALE, 62 * SCALE), "←   Settings", font=fnt(23 * SCALE, True), fill=(235, 237, 242))

    def group(y, label, rows):
        d.text((28 * SCALE, y * SCALE), label, font=fnt(13 * SCALE, True), fill=(168, 199, 250))
        card_top = y + 24
        card_h = len(rows) * 68
        rr(d, (20 * SCALE, card_top * SCALE, 520 * SCALE, (card_top + card_h) * SCALE), 20, fill=(18, 20, 24), outline=(38, 42, 50))
        ry = card_top
        for idx, (title, sub, toggle) in enumerate(rows):
            d.text((38 * SCALE, (ry + 14) * SCALE), title, font=fnt(14 * SCALE, True), fill=(235, 237, 242))
            d.text((38 * SCALE, (ry + 38) * SCALE), sub, font=fnt(11 * SCALE), fill=(160, 166, 176))
            if toggle is not None:
                t_bg = (168, 199, 250) if toggle else (58, 62, 70)
                rr(d, (452 * SCALE, (ry + 20) * SCALE, 502 * SCALE, (ry + 48) * SCALE), 14, fill=t_bg)
                knob_x = 488 if toggle else 466
                knob_col = (6, 46, 111) if toggle else (190, 194, 202)
                d.ellipse(((knob_x - 10) * SCALE, (ry + 24) * SCALE, (knob_x + 10) * SCALE, (ry + 44) * SCALE), fill=knob_col)
            if idx < len(rows) - 1:
                d.line((36 * SCALE, (ry + 68) * SCALE, 504 * SCALE, (ry + 68) * SCALE), fill=(34, 36, 42), width=2)
            ry += 68
        return card_top + card_h + 22

    ny = group(
        106,
        "Appearance (AMOLED Material You)",
        [
            ("Theme", "Dark • AMOLED Pure Black (#000000)", None),
            ("Material You dynamic color", "Use Android 12+ wallpaper palette", True),
            ("Accent color palette", "Play Sapphire Blue • Emerald • Iris Violet", None),
        ],
    )

    ny = group(
        ny,
        "Installer & Architecture",
        [
            ("Install method", "Standard PackageInstaller (Shizuku / Root optional)", None),
            ("Preferred CPU ABI", "Automatic (arm64-v8a primary)", None),
            ("Allow beta & alpha versions", "Include pre-release builds in version history", False),
        ],
    )

    ny = group(
        ny,
        "Downloads & Updates",
        [
            ("Download over Wi-Fi only", "Require unmetered network for large bundles", True),
            ("Auto-delete APK after install", "Clean staged archives post-commit", True),
            ("Auto-update on Wi-Fi + charging", "Android 12+ silent update ownership", True),
        ],
    )

    group(
        ny,
        "Privacy, Security & Source",
        [
            ("Verify APK signature & SHA-256", "Warn on signing certificate mismatch", True),
            ("Repository source", "APKMirror (robots.txt + rate-limit active)", None),
        ],
    )

    draw_status_and_gesture_bar(d, dark=True)
    out = img.resize((W // SCALE, H // SCALE), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "screenshot_settings_amoled.png"), optimize=True)
    return out


def wrap_in_phone_frame(screen_img: Image.Image) -> Image.Image:
    sw, sh = screen_img.size
    pad = 22
    fw, fh = sw + pad * 2, sh + pad * 2
    framed = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    d = ImageDraw.Draw(framed)

    # Outer titanium bezel
    d.rounded_rectangle((0, 0, fw - 1, fh - 1), radius=58, fill=(38, 42, 52, 255), outline=(92, 102, 124, 255), width=3)
    # Inner black glass border
    d.rounded_rectangle((8, 8, fw - 9, fh - 9), radius=50, fill=(10, 10, 12, 255))

    # Rounded mask for screen
    mask = Image.new("L", (sw, sh), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle((0, 0, sw - 1, sh - 1), radius=42, fill=255)
    framed.paste(screen_img, (pad, pad), mask)
    return framed


def render_hero_mockup(s_home, s_detail, s_lib, s_settings):
    cw, ch = 1920, 1040
    canvas = Image.new("RGBA", (cw, ch), (10, 16, 30, 255))
    d = ImageDraw.Draw(canvas)

    # Subtle Material You gradient backdrop bands
    for y in range(ch):
        t = y / ch
        r = int(10 + 14 * t)
        g = int(18 + 26 * t)
        b = int(38 + 48 * t)
        d.line([(0, y), (cw, y)], fill=(r, g, b, 255))

    # Decorative glow circles
    glow = Image.new("RGBA", (cw, ch), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-120, -180, 760, 700), fill=(11, 87, 208, 58))
    gd.ellipse((1180, 260, 2080, 1160), fill=(109, 74, 255, 48))
    canvas = Image.alpha_composite(canvas, glow)
    d = ImageDraw.Draw(canvas)

    # Top title banner
    d.rounded_rectangle((68, 52, 318, 92), radius=20, fill=(211, 227, 253, 32), outline=(168, 199, 250, 110), width=1)
    d.text((193, 72), "ANDROID 8.0 → 16 (API 26–36)", font=fnt(14, True), fill=(168, 199, 250), anchor="mm")
    d.text((68, 114), "MirrorStore", font=fnt(56, True), fill=(255, 255, 255))
    d.text(
        (68, 184),
        "Material You (Material 3) App Store Client & Split-APK / APKM Installer for Android",
        font=fnt(22),
        fill=(198, 210, 232),
    )

    # Place 4 framed phones side-by-side
    phones = [
        (s_home, "Home & Carousels"),
        (s_detail, "Variants & SHA-256"),
        (s_lib, "Downloads & Updates"),
        (s_settings, "AMOLED Settings"),
    ]
    target_w = 376
    start_x = 84
    gap = 84
    for idx, (shot, caption) in enumerate(phones):
        framed = wrap_in_phone_frame(shot)
        ratio = target_w / framed.width
        target_h = int(framed.height * ratio)
        resized = framed.resize((target_w, target_h), Image.Resampling.LANCZOS)
        px = start_x + idx * (target_w + gap)
        py = 250 if idx % 2 == 0 else 274
        canvas.paste(resized, (px, py), resized)
        d.text((px + target_w // 2, 232 if idx % 2 == 0 else 256), caption, font=fnt(15, True), fill=(168, 199, 250), anchor="mm")

    rgb = canvas.convert("RGB")
    rgb.save(os.path.join(OUT_DIR, "mockup_showcase.png"), quality=95, optimize=True)


if __name__ == "__main__":
    s1 = render_home_screen()
    s2 = render_detail_screen()
    s3 = render_library_installer_dark()
    s4 = render_settings_dark()
    render_hero_mockup(s1, s2, s3, s4)
    print("Generated screenshots & mockup in", OUT_DIR)
