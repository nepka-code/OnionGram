import os
import re
import struct
import zipfile

ROOT = r"C:\Users\23\Desktop\tdata\data\default-workspace\oniongram-android"
APK_SRC = r"C:\Users\23\Desktop\OnionGram.apk"

ANDROID_NS = "http://schemas.android.com/apk/res/android"


def patch_manifest_axml():
    src_path = os.path.join(ROOT, "_manifest_onigram.xml")
    data = open(src_path, "rb").read()

    root_type, root_hs, root_size = struct.unpack("<HHI", data[:8])
    assert root_type == 0x0003

    sp = 8
    t, hs, sz = struct.unpack("<HHI", data[sp : sp + 8])
    assert t == 0x0001
    sc, stc, flags, sstart, ststart = struct.unpack("<IIIII", data[sp + 8 : sp + 28])
    assert not (flags & 0x100), "Expected UTF-16 manifest string pool"
    offs = [struct.unpack("<I", data[sp + 28 + i * 4 : sp + 32 + i * 4])[0] for i in range(sc)]

    def getstr(i):
        p = sp + sstart + offs[i]
        n = struct.unpack("<H", data[p : p + 2])[0]
        p += 2
        if n & 0x8000:
            n = ((n & 0x7FFF) << 16) | struct.unpack("<H", data[p : p + 2])[0]
            p += 2
        return data[p : p + n * 2].decode("utf-16-le", "replace")

    all_strings = [getstr(i) for i in range(sc)]

    needed = [
        "com.oniongram.ui.OnionGramPreferencesActivity",
        "com.oniongram.browser.OnionBrowserActivity",
        "com.oniongram.ui.OnionDossierActivity",
        "com.oniongram.ui.OnionToolsActivity",
        "com.oniongram.ui.OnionHostActivity",
        "com.oniongram.ui.OnionEmergencyActivity",
        "com.oniongram.ui.OnionEmergencyChatActivity",
        "com.oniongram.ui.OnionPayActivity",
        "onion",
        "tor",
    ]
    to_add = [s for s in needed if s not in all_strings]

    pool_data = data[sp + sstart : sp + sz]
    added = b""
    new_offs = []
    for s in to_add:
        new_offs.append(len(pool_data) + len(added))
        enc = s.encode("utf-16-le")
        added += struct.pack("<H", len(s)) + enc + b"\x00\x00"

    new_sc = sc + len(to_add)
    new_sstart = 28 + new_sc * 4
    total_wo_pad = new_sstart + len(pool_data) + len(added)
    added += b"\x00" * ((-total_wo_pad) % 4)
    new_pool_size = new_sstart + len(pool_data) + len(added)
    final_offs = offs + new_offs

    pool = struct.pack("<HHI", 1, hs, new_pool_size)
    pool += struct.pack("<IIIII", new_sc, stc, flags, new_sstart, ststart)
    pool += b"".join(struct.pack("<I", o) for o in final_offs)
    pool += pool_data + added
    assert len(pool) == new_pool_size

    all_strings = all_strings + to_add
    idx = {}
    for i, s in enumerate(all_strings):
        if s not in idx:
            idx[s] = i

    i_ns = idx[ANDROID_NS]
    i_activity = idx["activity"]
    i_intent_filter = idx["intent-filter"]
    i_action = idx["action"]
    i_category = idx["category"]
    i_data = idx["data"]

    # Resource-mapped attribute indices (sorted ascending: 3 < 8 < 18 < 22 < 31 < 45)
    i_name = idx["name"]            # 3  (0x01010003)
    i_exported = idx["exported"]    # 8  (0x01010010)
    i_cfg = idx["configChanges"]    # 18 (0x0101001f)
    i_scheme = idx["scheme"]        # 22 (0x01010027)
    i_soft = idx["windowSoftInputMode"]  # 31 (0x0101022b)
    i_hw = idx["hardwareAccelerated"]    # 45 (0x010102d3)
    assert i_name < i_exported < i_cfg < i_scheme < i_soft < i_hw

    i_view = idx["android.intent.action.VIEW"]
    i_default = idx["android.intent.category.DEFAULT"]
    i_browsable = idx["android.intent.category.BROWSABLE"]

    i_pref_act = idx["com.oniongram.ui.OnionGramPreferencesActivity"]
    i_dossier_act = idx["com.oniongram.ui.OnionDossierActivity"]
    i_tools_act = idx["com.oniongram.ui.OnionToolsActivity"]
    i_host_act = idx["com.oniongram.ui.OnionHostActivity"]
    i_emerg_act = idx["com.oniongram.ui.OnionEmergencyActivity"]
    i_emerg_chat_act = idx["com.oniongram.ui.OnionEmergencyChatActivity"]
    i_pay_act = idx["com.oniongram.ui.OnionPayActivity"]
    i_browser_act = idx["com.oniongram.browser.OnionBrowserActivity"]
    i_onion = idx["onion"]
    i_tor = idx["tor"]

    def start_el(name_idx, attrs, line=0):
        ext = struct.pack("<IIII", line, 0xFFFFFFFF, 0xFFFFFFFF, name_idx)
        ext += struct.pack("<HHHHHH", 20, 20, len(attrs), 0, 0, 0)
        ab = b""
        for ns, nm, raw, dt, dv in attrs:
            ab += struct.pack("<IIIHBBI", ns, nm, raw, 8, 0, dt, dv)
        size = 8 + len(ext) + len(ab)
        return struct.pack("<HHI", 0x0102, 16, size) + ext + ab

    def end_el(name_idx, line=0):
        ext = struct.pack("<IIII", line, 0xFFFFFFFF, 0xFFFFFFFF, name_idx)
        return struct.pack("<HHI", 0x0103, 16, 24) + ext

    def build_activity(cls_idx, exported, with_onion_intent_filter=False):
        exp_val = 0xFFFFFFFF if exported else 0x0
        attrs = [
            (i_ns, i_name, cls_idx, 0x03, cls_idx),
            (i_ns, i_exported, 0xFFFFFFFF, 0x12, exp_val),
            (i_ns, i_cfg, 0xFFFFFFFF, 0x11, 0x06B0),
            (i_ns, i_soft, 0xFFFFFFFF, 0x11, 0x0010),
            (i_ns, i_hw, 0xFFFFFFFF, 0x12, 0xFFFFFFFF),
        ]
        out = start_el(i_activity, attrs)
        if with_onion_intent_filter:
            out += start_el(i_intent_filter, [])
            out += start_el(i_action, [(i_ns, i_name, i_view, 0x03, i_view)]) + end_el(i_action)
            out += start_el(i_category, [(i_ns, i_name, i_default, 0x03, i_default)]) + end_el(i_category)
            out += start_el(i_category, [(i_ns, i_name, i_browsable, 0x03, i_browsable)]) + end_el(i_category)
            out += start_el(i_data, [(i_ns, i_scheme, i_onion, 0x03, i_onion)]) + end_el(i_data)
            out += start_el(i_data, [(i_ns, i_scheme, i_tor, 0x03, i_tor)]) + end_el(i_data)
            out += end_el(i_intent_filter)
        out += end_el(i_activity)
        return out

    # Strip old bare OnionGram activity chunks from rest stream and re-insert complete ones
    onion_act_names = {
        "com.oniongram.ui.OnionGramPreferencesActivity",
        "com.oniongram.browser.OnionBrowserActivity",
        "com.oniongram.ui.OnionDossierActivity",
        "com.oniongram.ui.OnionToolsActivity",
        "com.oniongram.ui.OnionHostActivity",
        "com.oniongram.ui.OnionEmergencyActivity",
        "com.oniongram.ui.OnionEmergencyChatActivity",
        "com.oniongram.ui.OnionPayActivity",
    }
    rest = data[sp + sz :]
    cleaned_chunks = bytearray()
    p = 0
    skip_depth = 0
    inserted = False

    while p < len(rest):
        ct, chs, csz = struct.unpack("<HHI", rest[p : p + 8])
        chunk = rest[p : p + csz]
        p += csz

        if skip_depth > 0:
            if ct == 0x0102:
                skip_depth += 1
            elif ct == 0x0103:
                skip_depth -= 1
            continue

        if ct == 0x0102:
            el_name_idx = struct.unpack("<I", chunk[20:24])[0]
            el_name = all_strings[el_name_idx]
            if el_name == "activity":
                ac = struct.unpack("<H", chunk[28:30])[0]
                act_cls = None
                for a in range(ac):
                    ap = 36 + a * 20
                    _, anm, _, _, _, adt, adv = struct.unpack("<IIIHBBI", chunk[ap : ap + 20])
                    if anm == i_name and adt == 0x03:
                        act_cls = all_strings[adv]
                if act_cls in onion_act_names:
                    skip_depth = 1
                    continue

            cleaned_chunks += chunk
            if el_name == "application" and not inserted:
                cleaned_chunks += build_activity(i_pref_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_dossier_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_tools_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_host_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_emerg_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_emerg_chat_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_pay_act, exported=False, with_onion_intent_filter=False)
                cleaned_chunks += build_activity(i_browser_act, exported=True, with_onion_intent_filter=True)
                inserted = True
        else:
            cleaned_chunks += chunk

    assert inserted, "Failed to locate <application> tag in AndroidManifest.xml"
    final_axml = bytearray(data[:sp]) + bytearray(pool) + cleaned_chunks
    struct.pack_into("<I", final_axml, 4, len(final_axml))

    out_path = os.path.join(ROOT, "_manifest_v9.xml")
    open(out_path, "wb").write(final_axml)
    print(f"[OK] _manifest_v9.xml written ({len(final_axml)} bytes)")


def encode_utf8_len(n):
    if n >= 0x80:
        return bytes([((n >> 8) & 0x7F) | 0x80, n & 0xFF])
    return bytes([n])


def decode_utf8_len(buf, pos):
    b0 = buf[pos]
    if b0 & 0x80:
        return ((b0 & 0x7F) << 8) | buf[pos + 1], pos + 2
    return b0, pos + 1


def patch_utf8_axml_string_pool(raw_axml, old_str, new_str):
    root_type, root_hs, _ = struct.unpack("<HHI", raw_axml[:8])
    assert root_type == 0x0003
    sp = 8
    t, hs, sz = struct.unpack("<HHI", raw_axml[sp : sp + 8])
    assert t == 0x0001
    sc, stc, flags, sstart, ststart = struct.unpack("<IIIII", raw_axml[sp + 8 : sp + 28])
    assert flags & 0x100, "Expected UTF-8 string pool"
    assert stc == 0
    offs = [struct.unpack("<I", raw_axml[sp + 28 + i * 4 : sp + 32 + i * 4])[0] for i in range(sc)]

    strings = []
    for i in range(sc):
        p = sp + sstart + offs[i]
        _, p = decode_utf8_len(raw_axml, p)
        blen, p = decode_utf8_len(raw_axml, p)
        s = raw_axml[p : p + blen].decode("utf-8")
        strings.append(new_str if s == old_str else s)

    assert new_str in strings, f"{old_str} not found in AXML string pool"

    new_offs = []
    str_blob = bytearray()
    for s in strings:
        new_offs.append(len(str_blob))
        b = s.encode("utf-8")
        str_blob += encode_utf8_len(len(s)) + encode_utf8_len(len(b)) + b + b"\x00"

    new_sstart = 28 + sc * 4
    unpadded = new_sstart + len(str_blob)
    str_blob += b"\x00" * ((-unpadded) % 4)
    new_pool_sz = new_sstart + len(str_blob)

    pool = struct.pack("<HHI", 0x0001, hs, new_pool_sz)
    pool += struct.pack("<IIIII", sc, 0, flags, new_sstart, 0)
    pool += b"".join(struct.pack("<I", o) for o in new_offs)
    pool += str_blob

    out = bytearray(raw_axml[:sp]) + bytearray(pool) + bytearray(raw_axml[sp + sz :])
    struct.pack_into("<I", out, 4, len(out))
    return bytes(out)


def patch_account_xmls():
    with zipfile.ZipFile(APK_SRC, "r") as zf:
        for res_name, out_name in [("res/YPa.xml", "_xml_YPa.xml"), ("res/hUl.xml", "_xml_hUl.xml")]:
            raw = zf.read(res_name)
            patched = patch_utf8_axml_string_pool(raw, "org.telegram.messenger", "com.radolyn.onigram")
            open(os.path.join(ROOT, out_name), "wb").write(patched)
            print(f"[OK] {out_name} patched ({len(raw)} -> {len(patched)} bytes)")


def patch_browser_smali():
    path = os.path.join(ROOT, "_smali_classes", "org", "telegram", "messenger", "browser", "Browser.smali")
    txt = open(path, "r", encoding="utf-8").read()
    if "Lcom/oniongram/browser/OnionLinkHandler;->handleUri" in txt:
        print("[OK] Browser.smali already hooked")
        return

    anchor = (
        "    :cond_12\n"
        "    sget v3, Lorg/telegram/messenger/UserConfig;->selectedAccount:I"
    )
    hook = (
        "    :cond_12\n"
        "    invoke-static {v5, v4}, Lcom/oniongram/browser/OnionLinkHandler;->handleUri(Landroid/content/Context;Landroid/net/Uri;)Z\n\n"
        "    move-result v3\n\n"
        "    if-eqz v3, :cond_onion_pass\n\n"
        "    return-void\n\n"
        "    :cond_onion_pass\n"
        "    sget v3, Lorg/telegram/messenger/UserConfig;->selectedAccount:I"
    )
    txt_norm = txt.replace("\r\n", "\n")
    assert txt_norm.count(anchor) == 1, f"Expected 1 Browser.openUrl anchor, got {txt_norm.count(anchor)}"
    txt_out = txt_norm.replace(anchor, hook, 1)
    open(path, "w", encoding="utf-8", newline="\n").write(txt_out)
    print("[OK] Browser.smali hooked with OnionLinkHandler.handleUri")


def patch_ayu_infra_smali():
    path = os.path.join(ROOT, "_smali_classes", "com", "radolyn", "ayugram", "AyuInfra.smali")
    txt = open(path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    orig = txt

    # 1. Replace getAppVersion() -> "3.0.0" and getVersionString() -> "onionGram 3.0.0"
    app_ver_re = re.compile(r"\.method public static getAppVersion\(\)Ljava/lang/String;[\s\S]*?\.end method")
    clean_app_ver = (
        ".method public static getAppVersion()Ljava/lang/String;\n"
        "    .registers 1\n\n"
        '    const-string v0, "3.0.0"\n\n'
        "    return-object v0\n"
        ".end method"
    )
    txt, n0 = app_ver_re.subn(clean_app_ver, txt, count=1)
    assert n0 == 1, "Failed to patch getAppVersion() in AyuInfra.smali"

    ver_str_re = re.compile(r"\.method public static getVersionString\(\)Ljava/lang/String;[\s\S]*?\.end method")
    clean_ver_str = (
        ".method public static getVersionString()Ljava/lang/String;\n"
        "    .registers 1\n\n"
        '    const-string v0, "onionGram 3.0.0"\n\n'
        "    return-object v0\n"
        ".end method"
    )
    txt, n1 = ver_str_re.subn(clean_ver_str, txt, count=1)
    assert n1 == 1, "Failed to patch getVersionString() in AyuInfra.smali"

    # 2. Make isModified() return false (0x0) cleanly so no " mod <skull>" is appended
    is_mod_re = re.compile(
        r"\.method public static isModified\(\)Z[\s\S]*?\.end method"
    )
    clean_is_mod = (
        ".method public static isModified()Z\n"
        "    .registers 1\n\n"
        "    const/4 v0, 0x0\n\n"
        "    return v0\n"
        ".end method"
    )
    txt, n2 = is_mod_re.subn(clean_is_mod, txt, count=1)
    assert n2 == 1, "Failed to patch isModified() in AyuInfra.smali"

    if txt != orig:
        open(path, "w", encoding="utf-8", newline="\n").write(txt)
    print("[OK] AyuInfra.smali patched (OnionGram version string, isModified=false)")


def patch_contacts_controller_smali():
    path = os.path.join(ROOT, "_smali_classes", "org", "telegram", "messenger", "ContactsController.smali")
    txt = open(path, "r", encoding="utf-8").read().replace("\r\n", "\n")

    old_lit = '"org.telegram.messenger"'
    new_lit = '"com.radolyn.onigram"'
    if old_lit in txt:
        cnt = txt.count(old_lit)
        assert cnt == 3, f"Expected 3 exact accountType literals in ContactsController, got {cnt}"
        txt = txt.replace(old_lit, new_lit)
        open(path, "w", encoding="utf-8", newline="\n").write(txt)
        print(f"[OK] ContactsController.smali patched ({cnt} accountType literals -> com.radolyn.onigram)")
    else:
        assert new_lit in txt
        print("[OK] ContactsController.smali already patched")


def patch_ayu_inapp_and_alerts():
    aih_path = os.path.join(ROOT, "_smali_classes5", "com", "radolyn", "ayugram", "utils", "AyuInAppHandlers.smali")
    txt = open(aih_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    pkg_re = re.compile(
        r"const-wide (v\d+), -0x17f16be659d7L\s+"
        r"(?:\.line \d+\s+)?"
        r"invoke-static \{\1, v\d+\}, Lorg/lsposed/lsparanoid/Deobfuscator\$AyuGram4A\$TMessagesProj;->getString\(J\)Ljava/lang/String;\s+"
        r"move-result-object (v\d+|p\d+)"
    )
    if '"package:com.radolyn.onigram"' not in txt:
        txt, n = pkg_re.subn(r'const-string \2, "package:com.radolyn.onigram"', txt, count=1)
        assert n == 1, f"Expected 1 package URI in AyuInAppHandlers.smali, got {n}"
        open(aih_path, "w", encoding="utf-8", newline="\n").write(txt)
    print("[OK] AyuInAppHandlers.smali patched (package:com.radolyn.onigram)")

    alert_path = os.path.join(ROOT, "_smali_classes5", "com", "radolyn", "ayugram", "ui", "AlertUtils.smali")
    atxt = open(alert_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    aorig = atxt

    btn_re = re.compile(
        r"const-wide v1, -0x6c26be659d7L\s+"
        r"(?:\.line \d+\s+)?"
        r"invoke-static \{v1, v2\}, Lorg/lsposed/lsparanoid/Deobfuscator\$AyuGram4A\$TMessagesProj;->getString\(J\)Ljava/lang/String;\s+"
        r"move-result-object v1"
    )
    if '"@onion_gramm"' not in atxt:
        if '"@oniontygram"' in atxt:
            atxt = atxt.replace('"@oniontygram"', '"@onion_gramm"')
        else:
            atxt, n1 = btn_re.subn('const-string v1, "@onion_gramm"', atxt, count=1)
            assert n1 == 1, f"Failed to patch @onion_gramm button in AlertUtils.smali (n1={n1})"

    chan_re = re.compile(
        r"const-wide v0, -0x6ec6be659d7L\s+"
        r"(?:\.line \d+\s+)?"
        r"invoke-static \{v0, v1\}, Lorg/lsposed/lsparanoid/Deobfuscator\$AyuGram4A\$TMessagesProj;->getString\(J\)Ljava/lang/String;\s+"
        r"move-result-object p2"
    )
    if '"onion_gramm"' not in atxt:
        if '"oniontygram"' in atxt:
            atxt = atxt.replace('"oniontygram"', '"onion_gramm"')
        else:
            atxt, n2 = chan_re.subn('const-string p2, "onion_gramm"', atxt, count=1)
            assert n2 == 1, f"Failed to patch onion_gramm username in AlertUtils.smali (n2={n2})"

    if atxt != aorig:
        open(alert_path, "w", encoding="utf-8", newline="\n").write(atxt)
    print("[OK] AlertUtils.smali patched (@onion_gramm)")


def patch_settings_and_profile_smali():
    # 0. Hook OnionBoot.init(this) in ApplicationLoader.onCreate for app-wide theme persistence
    al_path = os.path.join(ROOT, "_smali_classes", "org", "telegram", "messenger", "ApplicationLoader.smali")
    al_txt = open(al_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    if "Lcom/oniongram/OnionBoot;->init" not in al_txt:
        al_anchor = "    invoke-super {p0}, Landroid/app/Application;->onCreate()V\n"
        al_hook = al_anchor + "\n    invoke-static {p0}, Lcom/oniongram/OnionBoot;->init(Landroid/content/Context;)V\n"
        assert al_txt.count(al_anchor) == 1, "ApplicationLoader.onCreate anchor mismatch"
        al_txt = al_txt.replace(al_anchor, al_hook, 1)
        open(al_path, "w", encoding="utf-8", newline="\n").write(al_txt)
        print("[OK] ApplicationLoader.smali hooked with OnionBoot.init")
    else:
        print("[OK] ApplicationLoader.smali already hooked")

    # 1. SettingsActivity.smali: distinct icons & colors for exteraGram, AyuGram, and OnionGram (preserving v0=this!)
    sa_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "SettingsActivity.smali")
    sa_orig = open(sa_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    sa_re = re.compile(
        r"    :cond_13a\n    :goto_13a\n[\s\S]*?    \.line 771\n"
    )
    clean_sa_block = (
        "    :cond_13a\n"
        "    :goto_13a\n"
        "    sget v2, Lorg/telegram/messenger/R$drawable;->ic_foreground_solid:I\n\n"
        "    const v6, -0x17cfd0\n\n"
        "    sget v3, Lorg/telegram/messenger/R$string;->Preferences:I\n\n"
        "    invoke-static {v3}, Lorg/telegram/messenger/LocaleController;->getString(I)Ljava/lang/String;\n\n"
        "    move-result-object v3\n\n"
        "    const/4 v5, -0x1\n\n"
        "    invoke-static {v5, v6, v6, v2, v3}, Lorg/telegram/ui/SettingsActivity$SettingCell$Factory;->of(IIIILjava/lang/CharSequence;)Lorg/telegram/ui/Components/UItem;\n\n"
        "    move-result-object v3\n\n"
        "    invoke-virtual {v1, v3}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    sget v2, Lorg/telegram/messenger/R$drawable;->ic_foreground_solid_ayu:I\n\n"
        "    const v6, -0x6a8f01\n\n"
        "    sget v3, Lorg/telegram/messenger/R$string;->AyuPreferences:I\n\n"
        "    invoke-static {v3}, Lorg/telegram/messenger/LocaleController;->getString(I)Ljava/lang/String;\n\n"
        "    move-result-object v3\n\n"
        "    const/4 v5, -0x2\n\n"
        "    invoke-static {v5, v6, v6, v2, v3}, Lorg/telegram/ui/SettingsActivity$SettingCell$Factory;->of(IIIILjava/lang/CharSequence;)Lorg/telegram/ui/Components/UItem;\n\n"
        "    .line 767\n"
        "    move-result-object v3\n\n"
        "    invoke-virtual {v1, v3}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    sget v2, Lorg/telegram/messenger/R$drawable;->ic_monochrome:I\n\n"
        "    const v6, -0xd6d6d2\n\n"
        "    sget v3, Lorg/telegram/messenger/R$string;->DebugMenuDisableWebViewDebug:I\n\n"
        "    invoke-static {v3}, Lorg/telegram/messenger/LocaleController;->getString(I)Ljava/lang/String;\n\n"
        "    move-result-object v3\n\n"
        "    const/4 v5, 0x4\n\n"
        "    invoke-static {v5, v6, v6, v2, v3}, Lorg/telegram/ui/SettingsActivity$SettingCell$Factory;->of(IIIILjava/lang/CharSequence;)Lorg/telegram/ui/Components/UItem;\n\n"
        "    move-result-object v3\n\n"
        "    invoke-virtual {v1, v3}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    .line 769\n"
        "    invoke-static {v4}, Lorg/telegram/ui/Components/UItem;->asShadow(Ljava/lang/CharSequence;)Lorg/telegram/ui/Components/UItem;\n\n"
        "    move-result-object v3\n\n"
        "    invoke-virtual {v1, v3}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
        "    .line 771\n"
    )
    sa_txt, nsa = sa_re.subn(clean_sa_block, sa_orig, count=1)
    assert nsa == 1, f"Failed to patch SettingsActivity rows block (nsa={nsa})"

    # 1a. Remove any legacy OnionPay row & click handler from SettingsActivity.smali
    pay_row_insert = (
        "    .line 808\n"
        "    :cond_3a3\n"
        "    sget v2, Lorg/telegram/messenger/R$drawable;->settings_stars:I\n\n"
        "    const-string v11, \"OnionPay\"\n\n"
        "    const v10, -0xff6716\n\n"
        "    const v9, -0xff8834\n\n"
        "    const/16 v12, 0x77\n\n"
        "    invoke-static {v12, v10, v9, v2, v11}, Lorg/telegram/ui/SettingsActivity$SettingCell$Factory;->of(IIIILjava/lang/CharSequence;)Lorg/telegram/ui/Components/UItem;\n\n"
        "    move-result-object v2\n\n"
        "    invoke-virtual {v1, v2}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z\n\n"
    )
    if pay_row_insert in sa_txt:
        sa_txt = sa_txt.replace(pay_row_insert, "    .line 808\n    :cond_3a3\n", 1)

    old_bad_click = (
        "    :cond_391\n"
        "    const/16 v2, 0x77\n\n"
        "    if-ne v0, v2, :cond_onionpay_skip\n\n"
        "    invoke-static/range {p0 .. p0}, Lcom/oniongram/ui/OnionMenuBridge;->openOnionPay(Ljava/lang/Object;)V\n\n"
        "    return-void\n\n"
        "    :cond_onionpay_skip\n"
        "    const/16 v2, 0xf\n"
    )
    if old_bad_click in sa_txt:
        sa_txt = sa_txt.replace(old_bad_click, "    :cond_391\n    const/16 v2, 0xf\n", 1)

    real_click_insert = (
        ".method private onClick(Lorg/telegram/ui/Components/UItem;Landroid/view/View;IFF)V\n"
        "    .registers 6\n\n"
        "    iget p2, p1, Lorg/telegram/ui/Components/UItem;->id:I\n\n"
        "    const/16 p3, 0x77\n\n"
        "    if-ne p2, p3, :cond_onionpay_not\n\n"
        "    invoke-static {p0}, Lcom/oniongram/ui/OnionMenuBridge;->openOnionPay(Ljava/lang/Object;)V\n\n"
        "    return-void\n\n"
        "    :cond_onionpay_not\n"
        "    .line 872\n"
        "    iget-object p2, p1, Lorg/telegram/ui/Components/UItem;->object:Ljava/lang/Object;\n"
    )
    if real_click_insert in sa_txt:
        sa_txt = sa_txt.replace(
            real_click_insert,
            ".method private onClick(Lorg/telegram/ui/Components/UItem;Landroid/view/View;IFF)V\n"
            "    .registers 6\n\n"
            "    .line 872\n"
            "    iget-object p2, p1, Lorg/telegram/ui/Components/UItem;->object:Ljava/lang/Object;\n",
            1,
        )

    if sa_txt != sa_orig:
        open(sa_path, "w", encoding="utf-8", newline="\n").write(sa_txt)
    print("[OK] SettingsActivity.smali patched (extera/Ayu/Onion icons, OnionPay removed)")

    # 1b. SettingsActivity$SettingCell$Factory.smali: also apply CENTER_CROP for id=4 (OnionGram)
    fac_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "SettingsActivity$SettingCell$Factory.smali")
    fac_orig = open(fac_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    old_fac = (
        "    const/4 p2, -0x2\n\n"
        "    if-ne p1, p2, :cond_22\n\n"
        "    goto :goto_25\n"
    )
    new_fac = (
        "    const/4 p2, -0x2\n\n"
        "    if-eq p1, p2, :cond_25\n\n"
        "    const/4 p2, 0x4\n\n"
        "    if-ne p1, p2, :cond_22\n\n"
        "    goto :goto_25\n"
    )
    if old_fac in fac_orig:
        fac_txt = fac_orig.replace(old_fac, new_fac, 1)
        open(fac_path, "w", encoding="utf-8", newline="\n").write(fac_txt)
        print("[OK] SettingsActivity$SettingCell$Factory.smali patched (CENTER_CROP for OnionGram row)")
    else:
        assert "const/4 p2, 0x4" in fac_orig
        print("[OK] SettingsActivity$SettingCell$Factory.smali already patched")

    # 2. ProfileActivity.smali:
    #    a) Restore openLocation Google Maps URL clobbered by binary string patch
    #    b) Add "Анализ аккаунта" with unique ID 0x6f and msg_stats icon for any userId != 0,
    #       and restore full red ReportBot (0x18) item for !isBot && !myProfile
    pa_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "ProfileActivity.smali")
    pa_txt = open(pa_path, "r", encoding="utf-8").read().replace("\r\n", "\n")

    if 'const-string v0, "http://funstat.in/"' in pa_txt:
        pa_txt = pa_txt.replace(
            'const-string v0, "http://funstat.in/"',
            'const-string v0, "http://maps.google.com/maps?q="',
            1,
        )

    old_menu_re = re.compile(
        r"    :cond_90d\n"
        r"    iget-wide v2, v1, Lorg/telegram/ui/ProfileActivity;->userId:J\n\n"
        r"    cmp-long v2, v2, v16\n\n"
        r"    if-eqz v2, :cond_938[\s\S]*?    :cond_938\n    if-eqz v0, :cond_94d\n"
    )
    new_menu_block = (
        "    :cond_90d\n"
        "    iget-wide v2, v1, Lorg/telegram/ui/ProfileActivity;->userId:J\n\n"
        "    cmp-long v2, v2, v16\n\n"
        "    if-eqz v2, :cond_938\n\n"
        "    iget-object v2, v1, Lorg/telegram/ui/ProfileActivity;->otherItem:Lorg/telegram/ui/ActionBar/ActionBarMenuItem;\n\n"
        "    if-eqz v2, :cond_onion_menu_done\n\n"
        "    sget v3, Lorg/telegram/messenger/R$drawable;->msg_stats:I\n\n"
        "    sget v4, Lorg/telegram/messenger/R$string;->DebugMenuWebViewDebugDisabled:I\n\n"
        "    invoke-static {v4}, Lorg/telegram/messenger/LocaleController;->getString(I)Ljava/lang/String;\n\n"
        "    move-result-object v4\n\n"
        "    const/16 v5, 0x6f\n\n"
        "    invoke-virtual {v2, v5, v3, v4}, Lorg/telegram/ui/ActionBar/ActionBarMenuItem;->addSubItem(IILjava/lang/CharSequence;)Lorg/telegram/ui/ActionBar/ActionBarMenuSubItem;\n\n"
        "    :cond_onion_menu_done\n"
        "    iget-boolean v2, v1, Lorg/telegram/ui/ProfileActivity;->isBot:Z\n\n"
        "    if-nez v2, :cond_938\n\n"
        "    iget-boolean v2, v1, Lorg/telegram/ui/ProfileActivity;->myProfile:Z\n\n"
        "    if-nez v2, :cond_938\n\n"
        "    iget-object v2, v1, Lorg/telegram/ui/ProfileActivity;->otherItem:Lorg/telegram/ui/ActionBar/ActionBarMenuItem;\n\n"
        "    sget v3, Lorg/telegram/messenger/R$drawable;->msg_report:I\n\n"
        "    sget v4, Lorg/telegram/messenger/R$string;->ReportBot:I\n\n"
        "    invoke-static {v4}, Lorg/telegram/messenger/LocaleController;->getString(I)Ljava/lang/String;\n\n"
        "    move-result-object v4\n\n"
        "    const/16 v5, 0x18\n\n"
        "    invoke-virtual {v2, v5, v3, v4}, Lorg/telegram/ui/ActionBar/ActionBarMenuItem;->addSubItem(IILjava/lang/CharSequence;)Lorg/telegram/ui/ActionBar/ActionBarMenuSubItem;\n\n"
        "    move-result-object v2\n\n"
        "    sget v3, Lorg/telegram/ui/ActionBar/Theme;->key_text_RedRegular:I\n\n"
        "    invoke-virtual {v1, v3}, Lorg/telegram/ui/ProfileActivity;->getThemedColor(I)I\n\n"
        "    move-result v4\n\n"
        "    invoke-virtual {v1, v3}, Lorg/telegram/ui/ProfileActivity;->getThemedColor(I)I\n\n"
        "    move-result v3\n\n"
        "    invoke-virtual {v2, v4, v3}, Lorg/telegram/ui/ActionBar/ActionBarMenuSubItem;->setColors(II)Lorg/telegram/ui/ActionBar/ActionBarMenuSubItem;\n\n"
        "    :cond_938\n"
        "    if-eqz v0, :cond_94d\n"
    )
    pa_txt, nm = old_menu_re.subn(new_menu_block, pa_txt, count=1)
    assert nm == 1, f"Failed to patch ProfileActivity menu block (nm={nm})"
    assert "funstat.in" not in pa_txt, "Residual funstat.in found in ProfileActivity.smali!"
    if pa_txt != open(pa_path, "r", encoding="utf-8").read().replace("\r\n", "\n"):
        open(pa_path, "w", encoding="utf-8", newline="\n").write(pa_txt)
    print("[OK] ProfileActivity.smali patched (openLocation restored + OSINT item 0x6f + Report 0x18 restored)")

    # 3. ProfileActivity$7.smali:
    #    Restore 0x18 ReportBottomSheet handler AND add 0x6f OnionDossierLauncher.open(this$0)
    p7_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "ProfileActivity$7.smali")
    p7_orig = open(p7_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    p7_txt = p7_orig

    old_p7_re = re.compile(
        r"    :cond_21a\n[\s\S]*?    :cond_229\n"
    )
    new_p7_block = (
        "    :cond_21a\n"
        "    const/16 v10, 0x18\n\n"
        "    if-ne p1, v10, :cond_onion_check_6f\n\n"
        "    iget-object v0, p0, Lorg/telegram/ui/ProfileActivity$7;->this$0:Lorg/telegram/ui/ProfileActivity;\n\n"
        "    invoke-virtual {v0}, Lorg/telegram/ui/ProfileActivity;->getDialogId()J\n\n"
        "    move-result-wide v4\n\n"
        "    invoke-static {v0, v4, v5}, Lorg/telegram/ui/ReportBottomSheet;->openChat(Lorg/telegram/ui/ActionBar/BaseFragment;J)V\n\n"
        "    goto/16 :goto_788\n\n"
        "    :cond_onion_check_6f\n"
        "    const/16 v10, 0x6f\n\n"
        "    if-ne p1, v10, :cond_229\n\n"
        "    iget-object v0, p0, Lorg/telegram/ui/ProfileActivity$7;->this$0:Lorg/telegram/ui/ProfileActivity;\n\n"
        "    invoke-static {v0}, Lcom/oniongram/ui/OnionDossierLauncher;->open(Ljava/lang/Object;)V\n\n"
        "    goto/16 :goto_788\n\n"
        "    :cond_229\n"
    )
    p7_txt, np7 = old_p7_re.subn(new_p7_block, p7_txt, count=1)
    assert np7 == 1, f"Failed to patch ProfileActivity$7.smali (np7={np7})"
    assert "funstat.in" not in p7_txt
    if p7_txt != p7_orig:
        open(p7_path, "w", encoding="utf-8", newline="\n").write(p7_txt)
    print("[OK] ProfileActivity$7.smali patched (0x18 Report restored + 0x6f -> OnionDossierLauncher.open)")


def patch_login_and_intro_smali():
    # 1. LoginActivity$PhoneView.smali:
    #    Disable Firebase SMS / Play Integrity / AppHash on custom-signed APK so auth.sendCode
    #    never stalls in infinite loading after Telegram sends the code to another device.
    pv_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "LoginActivity$PhoneView.smali")
    pv_orig = open(pv_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    pv_txt = pv_orig

    old_fb = (
        "    iput-boolean v0, v12, Lorg/telegram/tgnet/TLRPC$TL_codeSettings;->allow_firebase:Z\n\n"
        "    iput-boolean v0, v12, Lorg/telegram/tgnet/TLRPC$TL_codeSettings;->allow_app_hash:Z"
    )
    new_fb = (
        "    iput-boolean v5, v12, Lorg/telegram/tgnet/TLRPC$TL_codeSettings;->allow_firebase:Z\n\n"
        "    iput-boolean v5, v12, Lorg/telegram/tgnet/TLRPC$TL_codeSettings;->allow_app_hash:Z"
    )
    if old_fb in pv_txt:
        pv_txt = pv_txt.replace(old_fb, new_fb, 1)
    else:
        assert new_fb in pv_txt, "Failed to locate allow_firebase in LoginActivity$PhoneView.smali"

    # Also ensure needHideProgress(false) is ALWAYS called after auth.sendCode response
    old_prog = (
        "    invoke-static {p1}, Lorg/telegram/ui/LoginActivity;->-$$Nest$fgetisRequestingFirebaseSms(Lorg/telegram/ui/LoginActivity;)Z\n\n"
        "    move-result p1\n\n"
        "    if-nez p1, :cond_178"
    )
    new_prog = (
        "    const/4 p1, 0x0\n\n"
        "    if-nez p1, :cond_178"
    )
    if old_prog in pv_txt:
        pv_txt = pv_txt.replace(old_prog, new_prog, 1)

    if pv_txt != pv_orig:
        open(pv_path, "w", encoding="utf-8", newline="\n").write(pv_txt)
    print("[OK] LoginActivity$PhoneView.smali patched (allow_firebase=false, progress always hides)")

    # 2. IntroActivity.smali:
    #    Hide legacy OpenGL TextureView (blue cloud / cropped circle) and attach OnionIntroView
    ia_path = os.path.join(ROOT, "_smali7", "org", "telegram", "ui", "IntroActivity.smali")
    ia_orig = open(ia_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    ia_txt = ia_orig

    if "Lcom/oniongram/ui/OnionIntroView;->attach" not in ia_txt:
        old_intro = (
            "    .line 245\n"
            "    new-instance v7, Lorg/telegram/ui/IntroActivity$2;\n\n"
            "    invoke-direct {v7, v0}, Lorg/telegram/ui/IntroActivity$2;-><init>(Lorg/telegram/ui/IntroActivity;)V\n\n"
            "    invoke-virtual {v5, v7}, Landroid/view/TextureView;->setSurfaceTextureListener(Landroid/view/TextureView$SurfaceTextureListener;)V"
        )
        new_intro = (
            "    .line 245\n"
            "    const/16 v9, 0x8\n\n"
            "    invoke-virtual {v5, v9}, Landroid/view/View;->setVisibility(I)V\n\n"
            "    iget-object v7, v0, Lorg/telegram/ui/IntroActivity;->frameLayout2:Landroid/widget/FrameLayout;\n\n"
            "    invoke-static {v7}, Lcom/oniongram/ui/OnionIntroView;->attach(Landroid/widget/FrameLayout;)V"
        )
        assert ia_txt.count(old_intro) == 1, f"IntroActivity TextureView anchor mismatch ({ia_txt.count(old_intro)})"
        ia_txt = ia_txt.replace(old_intro, new_intro, 1)
        open(ia_path, "w", encoding="utf-8", newline="\n").write(ia_txt)
    print("[OK] IntroActivity.smali patched (legacy OpenGL cloud replaced with OnionIntroView)")

    # 3. DialogsActivity.smali (_smali_classes3): remove Onionresh overflow item
    da_path = os.path.join(ROOT, "_smali_classes3", "org", "telegram", "ui", "DialogsActivity.smali")
    da_orig = open(da_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    da_txt = da_orig
    da_old = "\n\n    invoke-static {v0, p0}, Lcom/oniongram/ui/OnionMenuBridge;->addEmergencyMenuItem(Ljava/lang/Object;Ljava/lang/Object;)V"
    if da_old in da_txt:
        da_txt = da_txt.replace(da_old, "", 1)
        open(da_path, "w", encoding="utf-8", newline="\n").write(da_txt)
    print("[OK] DialogsActivity.smali patched (Onionresh menu item removed)")

    # 4. Remove any legacy OnionAvatarDecor hooks from DialogCell.smali & BackupImageView.smali
    dc_path = os.path.join(ROOT, "_smali_classes3", "org", "telegram", "ui", "Cells", "DialogCell.smali")
    dc_orig = open(dc_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    dc_old = "\n    invoke-static {v1, v2}, Lcom/oniongram/ui/OnionAvatarDecor;->drawOnReceiver(Ljava/lang/Object;Landroid/graphics/Canvas;)V\n"
    if dc_old in dc_orig:
        dc_txt = dc_orig.replace(dc_old, "")
        open(dc_path, "w", encoding="utf-8", newline="\n").write(dc_txt)
    print("[OK] DialogCell.smali cleaned (avatar rings removed)")

    bv_path = os.path.join(ROOT, "_smali_classes3", "org", "telegram", "ui", "Components", "BackupImageView.smali")
    bv_orig = open(bv_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    bv_old = "\n    invoke-static {p0, p1}, Lcom/oniongram/ui/OnionAvatarDecor;->drawOnView(Landroid/view/View;Landroid/graphics/Canvas;)V\n"
    if bv_old in bv_orig:
        bv_txt = bv_orig.replace(bv_old, "")
        open(bv_path, "w", encoding="utf-8", newline="\n").write(bv_txt)
    print("[OK] BackupImageView.smali cleaned (avatar rings removed)")


if __name__ == "__main__":
    patch_manifest_axml()
    patch_account_xmls()
    patch_browser_smali()
    patch_ayu_infra_smali()
    patch_contacts_controller_smali()
    patch_ayu_inapp_and_alerts()
    patch_settings_and_profile_smali()
    patch_login_and_intro_smali()
    print("=== ALL V9 MANIFEST, XML, AND SMALI PATCHES APPLIED SUCCESSFULLY ===")
