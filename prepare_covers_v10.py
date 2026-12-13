import os
import struct
import zipfile
from PIL import Image, ImageDraw, ImageEnhance

ROOT = r"C:\Users\23\Desktop\tdata\data\default-workspace\oniongram-android"
BASE_APK = os.path.join(ROOT, "_base_oniongram_v5.apk")
ART_SRC = r"C:\Users\23\.gemini\antigravity\brain\efb2020a-c3b0-49c6-9d42-41e269f56a07\.user_uploaded\media_1796920497704_7ae51309.jpg"
LOGO_CLEAN = os.path.join(ROOT, "onion_logo_clean.png")

OUT_DIR = os.path.join(ROOT, "_covers_v10")
os.makedirs(OUT_DIR, exist_ok=True)


def load_cropped_squircle_art():
    """
    Loads the user's original dark textured squircle artwork and crops tightly around the squircle
    so there are zero black borders and zero double-framing.
    """
    src = ART_SRC if os.path.exists(ART_SRC) else LOGO_CLEAN
    im = Image.open(src).convert("RGBA")
    w, h = im.size
    # The uploaded artwork is 1024x873 with the textured squircle centered (~740x740 inside).
    # Crop tightly around the inner squircle (slight 2% inset so edges are rich textured graphite).
    side = int(min(w, h) * 0.84)
    cx, cy = w // 2, h // 2
    crop = im.crop((cx - side // 2, cy - side // 2, cx + side // 2, cy + side // 2))
    # Slight contrast boost so glowing plane trails pop sharply on all screens
    rgb = ImageEnhance.Contrast(crop.convert("RGB")).enhance(1.12)
    out = rgb.convert("RGBA")
    out.save(LOGO_CLEAN, format="PNG")
    return out


def make_clean_squircle_icon(art_rgba, size):
    """Renders the original textured artwork directly into a crisp squircle at target size."""
    s2 = size * 2
    resized = art_rgba.resize((s2, s2), Image.Resampling.LANCZOS)
    mask = Image.new("L", (s2, s2), 0)
    mdraw = ImageDraw.Draw(mask)
    radius = int(round(s2 * 0.24))
    mdraw.rounded_rectangle([0, 0, s2 - 1, s2 - 1], radius=radius, fill=255)
    out = Image.new("RGBA", (s2, s2), (0, 0, 0, 0))
    out.paste(resized, (0, 0), mask)
    return out.resize((size, size), Image.Resampling.LANCZOS)


def make_adaptive_background(art_rgba, size):
    """Creates the adaptive icon background from the dark textured graphite aesthetic."""
    # Sample a clean textured graphite tile from the top/side of the artwork and stretch smoothly
    w, h = art_rgba.size
    # Blend dark graphite gradient with subtle texture from upper edge
    bg = Image.new("RGBA", (size, size), (28, 29, 32, 255))
    px = bg.load()
    denom = max(1, (size - 1) * 2)
    for y in range(size):
        for x in range(size):
            t = (0.35 * x + 1.65 * y) / denom
            v = int(66 * (1 - t) + 22 * t)
            px[x, y] = (v, v + 1, v + 4, 255)
    return bg


def extract_glowing_plane_foreground(art_rgba, canvas_size, fill_ratio=0.64):
    """
    Extracts ONLY the bright glowing layered paper plane & trails (high luminance threshold > 86)
    so the adaptive foreground has ZERO square box artifacts.
    """
    w, h = art_rgba.size
    px = art_rgba.load()
    plane = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    opx = plane.load()

    min_x, min_y, max_x, max_y = w, h, 0, 0
    # Restrict extraction to central 74% to ignore outer squircle rim highlight
    margin = int(w * 0.13)
    for y in range(margin, h - margin):
        for x in range(margin, w - margin):
            r, g, b, _ = px[x, y]
            lum = int(0.299 * r + 0.587 * g + 0.114 * b)
            if lum > 86:
                alpha = min(255, int((lum - 86) * 255 / 135))
                if alpha > 20:
                    opx[x, y] = (242, 245, 250, alpha)
                    if x < min_x: min_x = x
                    if y < min_y: min_y = y
                    if x > max_x: max_x = x
                    if y > max_y: max_y = y

    if max_x <= min_x or max_y <= min_y:
        return art_rgba.resize((canvas_size, canvas_size), Image.Resampling.LANCZOS)

    pad = 8
    cropped = plane.crop((max(0, min_x - pad), max(0, min_y - pad), min(w, max_x + pad), min(h, max_y + pad)))
    pw, ph = cropped.size
    target = int(canvas_size * fill_ratio)
    scale = min(target / pw, target / ph)
    nw = max(1, int(round(pw * scale)))
    nh = max(1, int(round(ph * scale)))
    resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)

    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    canvas.paste(resized, ((canvas_size - nw) // 2, (canvas_size - nh) // 2), resized)
    return canvas


def encode_utf8_len(n):
    if n >= 0x80:
        return bytes([((n >> 8) & 0x7F) | 0x80, n & 0xFF])
    return bytes([n])


def decode_utf8_len(buf, pos):
    b0 = buf[pos]
    if b0 & 0x80:
        return ((b0 & 0x7F) << 8) | buf[pos + 1], pos + 2
    return b0, pos + 1


def svg_line_polygon(x1, y1, x2, y2, half_w):
    import math
    dx, dy = x2 - x1, y2 - y1
    ln = math.hypot(dx, dy)
    if ln == 0:
        return ""
    nx, ny = -dy / ln * half_w, dx / ln * half_w
    p1 = (x1 + nx, y1 + ny)
    p2 = (x2 + nx, y2 + ny)
    p3 = (x2 - nx, y2 - ny)
    p4 = (x1 - nx, y1 - ny)
    return f"M {p1[0]:.2f} {p1[1]:.2f} L {p2[0]:.2f} {p2[1]:.2f} L {p3[0]:.2f} {p3[1]:.2f} L {p4[0]:.2f} {p4[1]:.2f} Z"


def compile_splash_vector_xml():
    d = zipfile.ZipFile(BASE_APK, "r").read("res/fSN.xml")
    sp = 8
    t, hs, sz = struct.unpack("<HHI", d[sp : sp + 8])
    sc, stc, flags, sstart, ststart = struct.unpack("<IIIII", d[sp + 8 : sp + 28])
    offs = [struct.unpack("<I", d[sp + 28 + i * 4 : sp + 32 + i * 4])[0] for i in range(sc)]

    strings = []
    for i in range(sc):
        p = sp + sstart + offs[i]
        _, p = decode_utf8_len(d, p)
        bl, p = decode_utf8_len(d, p)
        strings.append(d[p : p + bl].decode("utf-8"))

    S = 1.75
    OX, OY = 72.5, 52.5
    def pt(x, y):
        return (OX + x * S, OY + y * S)

    w1a, w1b, w1c = pt(77, 23), pt(27, 42), pt(42, 50)
    w2a, w2b, w2c = pt(77, 23), pt(65, 66), pt(47, 54)
    fa, fb, fc = pt(42, 50), pt(45, 64), pt(53, 58)

    plane_left_path = (
        f"M {w1a[0]:.2f} {w1a[1]:.2f} L {w1b[0]:.2f} {w1b[1]:.2f} L {w1c[0]:.2f} {w1c[1]:.2f} Z "
        f"M {fa[0]:.2f} {fa[1]:.2f} L {fb[0]:.2f} {fb[1]:.2f} L {fc[0]:.2f} {fc[1]:.2f} Z"
    )
    plane_right_path = f"M {w2a[0]:.2f} {w2a[1]:.2f} L {w2b[0]:.2f} {w2b[1]:.2f} L {w2c[0]:.2f} {w2c[1]:.2f} Z"
    trails = [
        (28, 45, 14, 59, 2.2),
        (38, 53, 11, 80, 2.5),
        (42, 62, 15, 89, 2.4),
        (50, 67, 23, 94, 2.4),
        (62, 68, 46, 84, 2.1),
    ]
    trails_path = " ".join(svg_line_polygon(*pt(x1, y1), *pt(x2, y2), hw) for (x1, y1, x2, y2, hw) in trails)

    # Disable ugly gray circle + plane splash animation completely (make all splash paths empty & transparent)
    strings[14] = "M 0 0"
    strings[15] = "M 0 0"
    strings[19] = "M 0 0"
    strings[16] = "M 0 0"
    strings[18] = "M 0 0"

    new_offs = []
    blob = bytearray()
    for s in strings:
        new_offs.append(len(blob))
        b = s.encode("utf-8")
        blob += encode_utf8_len(len(s)) + encode_utf8_len(len(b)) + b + b"\x00"
    new_sstart = 28 + sc * 4
    unpad = new_sstart + len(blob)
    blob += b"\x00" * ((-unpad) % 4)
    new_sz = new_sstart + len(blob)

    pool = struct.pack("<HHI", 1, hs, new_sz)
    pool += struct.pack("<IIIII", sc, stc, flags, new_sstart, ststart)
    pool += b"".join(struct.pack("<I", o) for o in new_offs)
    pool += blob

    rest_b = bytes(d[sp + sz :])
    color_repl = {
        bytes.fromhex("42222bff"): bytes.fromhex("00000000"),
        bytes.fromhex("4f3139ff"): bytes.fromhex("00000000"),
        bytes.fromhex("ffaec3ff"): bytes.fromhex("00000000"),
        bytes.fromhex("ffcfdcff"): bytes.fromhex("00000000"),
    }
    for old_c, new_c in color_repl.items():
        rest_b = rest_b.replace(old_c, new_c)

    out = bytearray(d[:sp]) + bytearray(pool) + bytearray(rest_b)
    struct.pack_into("<I", out, 4, len(out))
    open(os.path.join(OUT_DIR, "res_fSN.xml"), "wb").write(out)
    print(f"[OK] Removed ugly launch splash vector animation ({len(out)} B)")


def patch_monochrome_vectors():
    S = 0.68
    OX, OY = 20.0, 20.0
    def pt(x, y):
        return (OX + x * S, OY + y * S)

    w1a, w1b, w1c = pt(77, 23), pt(27, 42), pt(42, 50)
    w2a, w2b, w2c = pt(77, 23), pt(65, 66), pt(47, 54)
    fa, fb, fc = pt(42, 50), pt(45, 64), pt(53, 58)

    p_wing1 = f"M {w1a[0]:.2f} {w1a[1]:.2f} L {w1b[0]:.2f} {w1b[1]:.2f} L {w1c[0]:.2f} {w1c[1]:.2f} Z"
    p_wing2 = f"M {w2a[0]:.2f} {w2a[1]:.2f} L {w2b[0]:.2f} {w2b[1]:.2f} L {w2c[0]:.2f} {w2c[1]:.2f} Z"
    p_fold = f"M {fa[0]:.2f} {fa[1]:.2f} L {fb[0]:.2f} {fb[1]:.2f} L {fc[0]:.2f} {fc[1]:.2f} Z"
    trails = [
        (28, 45, 14, 59, 1.3),
        (38, 53, 11, 80, 1.5),
        (42, 62, 15, 89, 1.4),
        (50, 67, 23, 94, 1.4),
        (62, 68, 46, 84, 1.2),
    ]
    p_trails = " ".join(svg_line_polygon(*pt(x1, y1), *pt(x2, y2), hw) for (x1, y1, x2, y2, hw) in trails)
    new_paths = [p_wing1, p_wing2, p_fold, p_trails]

    zf = zipfile.ZipFile(BASE_APK, "r")
    for res_name in ("res/3wQ.xml", "res/HzG.xml", "res/LLU.xml"):
        d = zf.read(res_name)
        sp = 8
        t, hs, sz = struct.unpack("<HHI", d[sp : sp + 8])
        sc, stc, flags, sstart, ststart = struct.unpack("<IIIII", d[sp + 8 : sp + 28])
        offs = [struct.unpack("<I", d[sp + 28 + i * 4 : sp + 32 + i * 4])[0] for i in range(sc)]

        strings = []
        for i in range(sc):
            p = sp + sstart + offs[i]
            _, p = decode_utf8_len(d, p)
            bl, p = decode_utf8_len(d, p)
            strings.append(d[p : p + bl].decode("utf-8"))

        pi = 0
        for i, s in enumerate(strings):
            if s.startswith("M54 "):
                strings[i] = new_paths[pi % len(new_paths)]
                pi += 1

        new_offs = []
        blob = bytearray()
        for s in strings:
            new_offs.append(len(blob))
            b = s.encode("utf-8")
            blob += encode_utf8_len(len(s)) + encode_utf8_len(len(b)) + b + b"\x00"
        new_sstart = 28 + sc * 4
        unpad = new_sstart + len(blob)
        blob += b"\x00" * ((-unpad) % 4)
        new_sz = new_sstart + len(blob)

        pool = struct.pack("<HHI", 1, hs, new_sz)
        pool += struct.pack("<IIIII", sc, stc, flags, new_sstart, ststart)
        pool += b"".join(struct.pack("<I", o) for o in new_offs)
        pool += blob

        out = bytearray(d[:sp]) + bytearray(pool) + bytearray(d[sp + sz :])
        struct.pack_into("<I", out, 4, len(out))
        open(os.path.join(OUT_DIR, res_name.replace("/", "_")), "wb").write(out)
        print(f"[OK] Patched monochrome {res_name}")


def main():
    art = load_cropped_squircle_art()
    print(f"[OK] Loaded clean full-frame artwork: {art.size}")

    # 1. Adaptive launcher foregrounds (pure bright glowing plane, zero dark box)
    for res_name, sz in [("res/NtV.webp", 108), ("res/133.webp", 162), ("res/9Qo.webp", 216), ("res/iE4.webp", 324), ("res/5cm.webp", 432)]:
        img = extract_glowing_plane_foreground(art, sz, fill_ratio=0.64)
        img.save(os.path.join(OUT_DIR, res_name.replace("/", "_")), format="WEBP", quality=95)
        print(f"[OK] Adaptive FG {res_name} ({sz}x{sz})")

    # 2. Adaptive launcher backgrounds
    for res_name, sz in [("res/AtC.webp", 108), ("res/4kp.webp", 162), ("res/ByQ.webp", 216), ("res/BZn.webp", 324), ("res/gSt.webp", 432)]:
        img = make_adaptive_background(art, sz)
        img.save(os.path.join(OUT_DIR, res_name.replace("/", "_")), format="WEBP", quality=95)
        print(f"[OK] Adaptive BG {res_name} ({sz}x{sz})")

    # 3. Legacy ic_launcher & ic_launcher_round — direct full-frame artwork squircle!
    for res_name, sz in [("res/SnS.webp", 144), ("res/j_H.webp", 144), ("res/-66.webp", 192), ("res/sKa.webp", 192)]:
        img = make_clean_squircle_icon(art, sz)
        img.save(os.path.join(OUT_DIR, res_name.replace("/", "_")), format="WEBP", quality=95)
        print(f"[OK] Legacy {res_name} ({sz}x{sz})")

    # 4. Intro logo (used by OnionIntroView!) — direct full-frame artwork squircle!
    for res_name, sz in [("res/jTU.png", 138), ("res/xCh.png", 196), ("res/JSs.png", 274), ("res/ePh.png", 414)]:
        img = make_clean_squircle_icon(art, sz)
        img.save(os.path.join(OUT_DIR, res_name.replace("/", "_")), format="PNG", optimize=True)
        print(f"[OK] Intro {res_name} ({sz}x{sz})")

    compile_splash_vector_xml()
    patch_monochrome_vectors()


if __name__ == "__main__":
    main()
