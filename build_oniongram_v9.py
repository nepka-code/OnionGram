import concurrent.futures
import glob
import os
import re
import shutil
import struct
import subprocess
import time
import zipfile

ROOT = r"C:\Users\23\Desktop\tdata\data\default-workspace\oniongram-android"
JAVA = r"C:\Users\23\Downloads\дискорофобия\tools\jdk-17.0.10+7-jre\bin\java.exe"
SMALI_JAR = r"C:\Users\23\Downloads\дискорофобия\tools\smali.jar"
APKSIGNER_JAR = r"C:\Users\23\Downloads\дискорофобия\tools\uber-apk-signer.jar"
ECJ_JAR = os.path.join(ROOT, "_tools_ecj.jar")
R8_JAR = os.path.join(ROOT, "_tools", "r8.jar")
ANDROID_JAR = os.path.join(ROOT, "_tools", "android.jar")
KEYSTORE = os.path.join(ROOT, "oniongram_new.keystore")

DESKTOP_ONIONGRAM = r"C:\Users\23\Desktop\OnionGram.apk"
DESKTOP_SIGNED = r"C:\Users\23\Desktop\OnionGram-Onigram-signed.apk"
WORKSPACE_OUT = os.path.join(ROOT, "OnionGram.apk")
BASE_BACKUP = os.path.join(ROOT, "_base_oniongram_v5.apk")

KEEP_NAMES = {"AyuPreferences", "ExportDataTitle", "ImportDataTitle", "AyuAttachments", "AyuDatabase"}
ENTRY_RE = re.compile(r'(<string name="([^"]+)"[^>]*>)(.*?)(</string>)', re.S)

KEEP_BIN_SUBSTR = [
    "AyuGram Preferences",
    "AyuGram Attachments Folder",
    "AyuGram Messages Database",
    "Export AyuGram Database?",
    "Import AyuGram Database?",
    "AyuGram-Version",
]


def patch_xml_text(text):
    def repl(m):
        open_tag, name, value, close_tag = m.group(1), m.group(2), m.group(3), m.group(4)
        new_val = value.replace("oniontygram", "onion_gramm")
        if name not in KEEP_NAMES:
            if "AyuGram" in new_val:
                new_val = new_val.replace("AyuGram", "onionGram")
            if "OnionGram" in new_val:
                new_val = new_val.replace("OnionGram", "onionGram")
        if new_val == value:
            return m.group(0)
        return open_tag + new_val + close_tag

    return ENTRY_RE.sub(repl, text)


def parse_locbin(raw):
    count = struct.unpack("<I", raw[:4])[0]
    p = 4
    entries = []
    for _ in range(count):
        h = struct.unpack("<I", raw[p : p + 4])[0]
        p += 4
        b = raw[p]
        if b < 0xFE:
            n = b
            plen = 1
            p += 1
        else:
            n = raw[p + 1] | (raw[p + 2] << 8) | (raw[p + 3] << 16)
            plen = 4
            p += 4
        s = raw[p : p + n]
        p += n
        pad = (4 - ((plen + n) % 4)) % 4
        p += pad
        entries.append((h, s))
    return entries


def build_locbin(entries):
    out = bytearray(struct.pack("<I", len(entries)))
    for h, s in entries:
        out += struct.pack("<I", h)
        n = len(s)
        if n < 0xFE:
            out.append(n)
            plen = 1
        else:
            out.append(0xFE)
            out += bytes([n & 0xFF, (n >> 8) & 0xFF, (n >> 16) & 0xFF])
            plen = 4
        out += s
        pad = (4 - ((plen + n) % 4)) % 4
        out += b"\x00" * pad
    return bytes(out)


INTRO_HASHES = {0x50986CE2, 0x80D61324, 0xB87999C1, 0xE8B74003}


def patch_locbin(raw):
    entries = parse_locbin(raw)
    changed = 0
    out = []
    for h, s in entries:
        t = s.decode("utf-8", "replace")
        t2 = t
        if "oniontygram" in t2:
            t2 = t2.replace("oniontygram", "onion_gramm")
        if h in INTRO_HASHES and "**Telegram**" in t2:
            t2 = t2.replace("**Telegram**", "**onionGram**")
        if "AyuGram" in t2 and not any(k in t2 for k in KEEP_BIN_SUBSTR):
            t2 = t2.replace("AyuGram", "onionGram")
        if "OnionGram" in t2:
            t2 = t2.replace("OnionGram", "onionGram")
        if t2 != t:
            changed += 1
            s = t2.encode("utf-8")
        out.append((h, s))
    return build_locbin(out), changed


def compile_classes9_dex():
    t0 = time.time()
    out_stubs = os.path.join(ROOT, "_classes_stubs_v9")
    out_cls = os.path.join(ROOT, "_classes_v9")
    out_dex = os.path.join(ROOT, "_dex_v9_c9")
    for d in (out_stubs, out_cls, out_dex):
        if os.path.exists(d):
            shutil.rmtree(d)
        os.makedirs(d, exist_ok=True)

    # 1. Compile compile-only Telegram/exteraGram stubs (NOT packaged into classes9.dex!)
    stub_files = sorted(glob.glob(os.path.join(ROOT, "_compile_stubs", "**", "*.java"), recursive=True))
    ecj_cp = ANDROID_JAR
    d8_libs = ["--lib", ANDROID_JAR]
    if stub_files:
        cmd_stubs = [
            JAVA,
            "-jar",
            ECJ_JAR,
            "-encoding",
            "UTF-8",
            "-1.8",
            "-nowarn",
            "-classpath",
            ANDROID_JAR,
            "-d",
            out_stubs,
        ] + stub_files
        rs = subprocess.run(cmd_stubs, capture_output=True, text=True)
        if rs.returncode != 0:
            raise RuntimeError(f"ECJ stubs failed:\n{rs.stdout}\n{rs.stderr}")
        ecj_cp = ANDROID_JAR + os.pathsep + out_stubs
        d8_libs += ["--classpath", out_stubs]

    # 2. Compile com/oniongram/** sources against Android + Telegram stubs
    java_files = sorted(glob.glob(os.path.join(ROOT, "src", "main", "java", "**", "*.java"), recursive=True))
    assert len(java_files) >= 10, f"Expected >=10 Java files, found {len(java_files)}"

    cmd_ecj = [
        JAVA,
        "-jar",
        ECJ_JAR,
        "-encoding",
        "UTF-8",
        "-1.8",
        "-nowarn",
        "-classpath",
        ecj_cp,
        "-d",
        out_cls,
    ] + java_files
    r1 = subprocess.run(cmd_ecj, capture_output=True, text=True)
    if r1.returncode != 0:
        raise RuntimeError(f"ECJ failed:\n{r1.stdout}\n{r1.stderr}")

    class_files = sorted(glob.glob(os.path.join(out_cls, "**", "*.class"), recursive=True))
    cmd_d8 = [
        JAVA,
        "-cp",
        R8_JAR,
        "com.android.tools.r8.D8",
        "--min-api",
        "24",
    ] + d8_libs + [
        "--output",
        out_dex,
    ] + class_files
    r2 = subprocess.run(cmd_d8, capture_output=True, text=True)
    if r2.returncode != 0:
        raise RuntimeError(f"D8 failed:\n{r2.stdout}\n{r2.stderr}")

    dex_path = os.path.join(out_dex, "classes.dex")
    magic = open(dex_path, "rb").read(8)
    assert magic == b"dex\n037\x00", f"Unexpected classes9.dex magic: {magic}"
    print(f"[OK] Compiled {len(java_files)} Java files -> {len(class_files)} classes -> classes9.dex ({os.path.getsize(dex_path)} B, ver=037) in {time.time()-t0:.1f}s")
    return dex_path


def latest_mtime_in_dir(folder):
    latest = 0.0
    for root_dir, _, files in os.walk(folder):
        for fn in files:
            if fn.endswith(".smali"):
                mt = os.path.getmtime(os.path.join(root_dir, fn))
                if mt > latest:
                    latest = mt
    return latest


def assemble_one_smali(job):
    smali_dir, out_dex, heap = job
    t0 = time.time()
    if os.path.exists(out_dex) and open(out_dex, "rb").read(8) == b"dex\n037\x00":
        if os.path.getmtime(out_dex) >= latest_mtime_in_dir(smali_dir):
            return os.path.basename(out_dex), os.path.getsize(out_dex), 0.0

    if os.path.exists(out_dex):
        os.remove(out_dex)

    cmd = [
        JAVA,
        f"-Xmx{heap}",
        "-jar",
        SMALI_JAR,
        "a",
        "-a",
        "24",
        smali_dir,
        "-o",
        out_dex,
    ]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0 or not os.path.exists(out_dex):
        raise RuntimeError(f"smali failed for {smali_dir} (rc={r.returncode}):\n{r.stdout}\n{r.stderr}")
    magic = open(out_dex, "rb").read(8)
    assert magic == b"dex\n037\x00", f"DEX {out_dex} has wrong magic {magic} (expected 037)!"
    return os.path.basename(out_dex), os.path.getsize(out_dex), time.time() - t0


def assemble_all_smali_dex():
    dex_dir = os.path.join(ROOT, "_build_dex_v9")
    os.makedirs(dex_dir, exist_ok=True)

    jobs = [
        (os.path.join(ROOT, "_smali_classes"), os.path.join(dex_dir, "classes.dex"), "2560m"),
        (os.path.join(ROOT, "_smali_classes3"), os.path.join(dex_dir, "classes3.dex"), "1536m"),
        (os.path.join(ROOT, "_smali_classes4"), os.path.join(dex_dir, "classes4.dex"), "1536m"),
        (os.path.join(ROOT, "_smali_classes5"), os.path.join(dex_dir, "classes5.dex"), "1536m"),
        (os.path.join(ROOT, "_smali_classes6"), os.path.join(dex_dir, "classes6.dex"), "1536m"),
        (os.path.join(ROOT, "_smali7"), os.path.join(dex_dir, "classes7.dex"), "2560m"),
    ]

    # Run 3 at a time so total heap stays comfortable
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        for name, sz, dt in pool.map(assemble_one_smali, jobs):
            print(f"[OK] Assembled {name} ({sz:,} B, ver=037) in {dt:.1f}s")

    return dex_dir


def ensure_clean_base_apk():
    if not os.path.exists(BASE_BACKUP):
        assert os.path.exists(DESKTOP_ONIONGRAM), "Missing base OnionGram.apk"
        # Verify DESKTOP_ONIONGRAM still has 5700+ stored entries before backing up
        with zipfile.ZipFile(DESKTOP_ONIONGRAM, "r") as zf:
            stored = sum(1 for i in zf.infolist() if i.compress_type == zipfile.ZIP_STORED)
        assert stored > 5000, f"Unexpected stored count {stored} in {DESKTOP_ONIONGRAM}"
        shutil.copy2(DESKTOP_ONIONGRAM, BASE_BACKUP)
        print(f"[OK] Backed up clean base APK -> {BASE_BACKUP} ({stored} ZIP_STORED entries)")
    return BASE_BACKUP


def package_and_sign(dex_dir, classes9_path, base_apk):
    replacements = {
        "AndroidManifest.xml": open(os.path.join(ROOT, "_manifest_v9.xml"), "rb").read(),
        "resources.arsc": open(os.path.join(ROOT, "_arsc_new.bin"), "rb").read().replace(b"OnionGram", b"onionGram"),
        "res/YPa.xml": open(os.path.join(ROOT, "_xml_YPa.xml"), "rb").read(),
        "res/hUl.xml": open(os.path.join(ROOT, "_xml_hUl.xml"), "rb").read(),
        "classes.dex": open(os.path.join(dex_dir, "classes.dex"), "rb").read(),
        "classes3.dex": open(os.path.join(dex_dir, "classes3.dex"), "rb").read(),
        "classes4.dex": open(os.path.join(dex_dir, "classes4.dex"), "rb").read(),
        "classes5.dex": open(os.path.join(dex_dir, "classes5.dex"), "rb").read(),
        "classes6.dex": open(os.path.join(dex_dir, "classes6.dex"), "rb").read(),
        "classes7.dex": open(os.path.join(dex_dir, "classes7.dex"), "rb").read(),
        "classes9.dex": open(classes9_path, "rb").read(),
    }

    covers_dir = os.path.join(ROOT, "_covers_v10")
    cover_map = {
        "res/NtV.webp": "res_NtV.webp",
        "res/133.webp": "res_133.webp",
        "res/9Qo.webp": "res_9Qo.webp",
        "res/iE4.webp": "res_iE4.webp",
        "res/5cm.webp": "res_5cm.webp",
        "res/AtC.webp": "res_AtC.webp",
        "res/4kp.webp": "res_4kp.webp",
        "res/ByQ.webp": "res_ByQ.webp",
        "res/BZn.webp": "res_BZn.webp",
        "res/gSt.webp": "res_gSt.webp",
        "res/SnS.webp": "res_SnS.webp",
        "res/j_H.webp": "res_j_H.webp",
        "res/-66.webp": "res_-66.webp",
        "res/sKa.webp": "res_sKa.webp",
        "res/jTU.png": "res_jTU.png",
        "res/xCh.png": "res_xCh.png",
        "res/JSs.png": "res_JSs.png",
        "res/ePh.png": "res_ePh.png",
        "res/fSN.xml": "res_fSN.xml",
        "res/3wQ.xml": "res_3wQ.xml",
        "res/HzG.xml": "res_HzG.xml",
        "res/LLU.xml": "res_LLU.xml",
    }
    loaded_covers = 0
    for res_key, fn in cover_map.items():
        fp = os.path.join(covers_dir, fn)
        if os.path.exists(fp):
            replacements[res_key] = open(fp, "rb").read()
            loaded_covers += 1
    print(f"[OK] Loaded {loaded_covers}/{len(cover_map)} OnionGram cover/monochrome/splash assets")

    unsigned_apk = os.path.join(ROOT, "_oniongram_v9_unsigned.apk")
    if os.path.exists(unsigned_apk):
        os.remove(unsigned_apk)

    stored_count = 0
    deflated_count = 0

    with zipfile.ZipFile(base_apk, "r") as zin, zipfile.ZipFile(unsigned_apk, "w") as zout:
        written = set()
        for item in zin.infolist():
            name = item.filename
            if name.startswith("META-INF/") and (
                name.endswith(".RSA") or name.endswith(".SF") or name.endswith(".MF") or name.endswith(".EC")
            ):
                continue

            data = replacements.get(name)
            if data is None:
                data = zin.read(name)

            if (name.startswith("assets/ayu_locales/") or name.startswith("assets/extera_locales/")) and name.endswith(".xml"):
                txt = data.decode("utf-8")
                txt2 = patch_xml_text(txt)
                if txt2 != txt:
                    data = txt2.encode("utf-8")
            elif name.startswith("assets/localization_") and name.endswith(".bin"):
                data2, changed = patch_locbin(data)
                if changed:
                    data = data2

            zi = zipfile.ZipInfo(name)
            zi.date_time = item.date_time
            zi.external_attr = item.external_attr

            # Preserve exact ZIP_STORED vs ZIP_DEFLATED from vanilla/base APK
            if name == "resources.arsc":
                compress_type = zipfile.ZIP_STORED
            elif name == "AndroidManifest.xml" or (name.startswith("classes") and name.endswith(".dex")):
                compress_type = zipfile.ZIP_DEFLATED
            else:
                compress_type = item.compress_type

            zi.compress_type = compress_type
            if compress_type == zipfile.ZIP_STORED:
                align = 4096 if name.endswith(".so") else 4
                pos = zout.fp.tell()
                header_len = 30 + len(zi.filename.encode("utf-8"))
                pad = (-(pos + header_len)) % align
                zi.extra = b"\x00" * pad
                stored_count += 1
            else:
                zi.extra = b""
                deflated_count += 1

            zout.writestr(zi, data)
            written.add(name)

        if "classes9.dex" not in written:
            zi = zipfile.ZipInfo("classes9.dex")
            zi.date_time = (2026, 12, 8, 12, 0, 0)
            zi.compress_type = zipfile.ZIP_DEFLATED
            zout.writestr(zi, replacements["classes9.dex"])
            deflated_count += 1

        # Bundle Bob-rendered studio 3D PNG & 360-degree WebP turntable atlases under assets/onion_3d/
        bob3d_dir = os.path.join(ROOT, "_bob_3d", "final")
        if os.path.isdir(bob3d_dir):
            packed_3d = 0
            for fn in sorted(os.listdir(bob3d_dir)):
                low = fn.lower()
                if not (low.endswith(".png") or low.endswith(".webp")):
                    continue
                arc_name = f"assets/onion_3d/{fn}"
                if arc_name in written:
                    continue
                zi = zipfile.ZipInfo(arc_name)
                zi.date_time = (2026, 12, 24, 23, 20, 0)
                zi.compress_type = zipfile.ZIP_DEFLATED
                zout.writestr(zi, open(os.path.join(bob3d_dir, fn), "rb").read())
                written.add(arc_name)
                deflated_count += 1
                packed_3d += 1
            print(f"[OK] Bundled {packed_3d} Bob 3D studio assets (PNG + 360° WebP atlases) into assets/onion_3d/")

    print(f"[OK] Unsigned APK built ({os.path.getsize(unsigned_apk):,} B | STORED={stored_count}, DEFLATED={deflated_count})")

    sign_dir = os.path.join(ROOT, "_signed_v9")
    if os.path.exists(sign_dir):
        shutil.rmtree(sign_dir)
    os.makedirs(sign_dir, exist_ok=True)

    cmd_sign = [
        JAVA,
        "-jar",
        APKSIGNER_JAR,
        "--apks",
        unsigned_apk,
        "--out",
        sign_dir,
        "--ks",
        KEYSTORE,
        "--ksAlias",
        "oniongram",
        "--ksPass",
        "oniongram123",
        "--ksKeyPass",
        "oniongram123",
    ]
    rs = subprocess.run(cmd_sign, capture_output=True, text=True)
    print(rs.stdout[-1200:])
    if rs.returncode != 0:
        raise RuntimeError(f"uber-apk-signer failed:\n{rs.stdout}\n{rs.stderr}")

    signed_files = [os.path.join(sign_dir, f) for f in os.listdir(sign_dir) if f.endswith(".apk")]
    assert len(signed_files) == 1, f"Expected 1 signed APK, found {signed_files}"
    signed_apk = signed_files[0]

    for dst in (DESKTOP_SIGNED, DESKTOP_ONIONGRAM, WORKSPACE_OUT):
        shutil.copy2(signed_apk, dst)
        print(f"[DELIVERED] {dst} ({os.path.getsize(dst):,} bytes)")

    os.remove(unsigned_apk)


if __name__ == "__main__":
    t_start = time.time()
    # Apply/verify all patches first
    import patch_all_v9
    patch_all_v9.patch_manifest_axml()
    patch_all_v9.patch_account_xmls()
    patch_all_v9.patch_browser_smali()
    patch_all_v9.patch_ayu_infra_smali()
    patch_all_v9.patch_contacts_controller_smali()
    patch_all_v9.patch_ayu_inapp_and_alerts()
    patch_all_v9.patch_settings_and_profile_smali()
    patch_all_v9.patch_login_and_intro_smali()

    base_apk = ensure_clean_base_apk()
    c9 = compile_classes9_dex()
    dex_dir = assemble_all_smali_dex()
    package_and_sign(dex_dir, c9, base_apk)
    print(f"=== BUILD_ONIONGRAM_V9 COMPLETED IN {time.time() - t_start:.1f}s ===")
