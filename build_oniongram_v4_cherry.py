import concurrent.futures
import glob
import os
import re
import shutil
import struct
import subprocess
import time
import zipfile
from PIL import Image

WORK = r"C:\Users\23\Desktop\tdata\data\default-workspace\oniongram-v4-cherry"
OLD_ROOT = r"C:\Users\23\Desktop\tdata\data\default-workspace\oniongram-android"
JAVA = r"C:\Users\23\Downloads\дискорофобия\tools\jdk-17.0.10+7-jre\bin\java.exe"
SMALI_JAR = r"C:\Users\23\Downloads\дискорофобия\tools\smali.jar"
APKTOOL_JAR = r"C:\Users\23\Downloads\дискорофобия\tools\apktool.jar"
APKSIGNER_JAR = r"C:\Users\23\Downloads\дискорофобия\tools\uber-apk-signer.jar"
ECJ_JAR = os.path.join(OLD_ROOT, "_tools_ecj.jar")
R8_JAR = os.path.join(OLD_ROOT, "_tools", "r8.jar")
ANDROID_JAR = os.path.join(OLD_ROOT, "_tools", "android.jar")
KEYSTORE = os.path.join(OLD_ROOT, "oniongram_new.keystore")
COVER_PNG = os.path.join(OLD_ROOT, "_covers_v10", "res_ePh.png")
BOB3D_DIR = os.path.join(OLD_ROOT, "_bob_3d", "final")

DESKTOP_ONIONGRAM = r"C:\Users\23\Desktop\OnionGram.apk"
DESKTOP_V4 = r"C:\Users\23\Desktop\OnionGram-4.0.0.apk"
WORKSPACE_OUT = os.path.join(WORK, "OnionGram-4.0.0.apk")

EXCLUDED_JAVA = {
    "OnionMainPreferencesActivity.java",
    "OnionCustomizationPreferencesActivity.java",
    "OnionRouterPreferencesActivity.java",
    "OnionFunstatPreferencesActivity.java",
    "OnionPrivacyPreferencesActivity.java",
    "OnionAntiblockPreferencesActivity.java",
}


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


def patch_locbin(raw):
    entries = parse_locbin(raw)
    changed = 0
    out = []
    for h, s in entries:
        t = s.decode("utf-8", "replace")
        t2 = t
        for old_s, new_s in (
            ("CherrygramAPKs", "onion_gramm"),
            ("CherrygramBeta", "onion_gramm"),
            ("CherrygramSupport", "oniongramchat"),
            ("CherrygramChat", "oniongramchat"),
            ("Cherrygram", "onionGram"),
            ("CherryGram", "onionGram"),
            ("cherrygram", "onionGram"),
        ):
            if old_s in t2:
                t2 = t2.replace(old_s, new_s)
        if t2 != t:
            changed += 1
            s = t2.encode("utf-8")
        out.append((h, s))
    return build_locbin(out), changed


def replace_smali_method_body(txt, header_line, body_lines):
    pattern = re.compile(
        r"(^" + re.escape(header_line) + r"\r?\n)(.*?)(\r?\n\.end method)",
        re.M | re.S,
    )
    m = pattern.search(txt)
    assert m, f"Method header not found: {header_line}"
    return txt[: m.start()] + m.group(1) + body_lines + m.group(3) + txt[m.end() :]


def patch_cherry_smali():
    # 1. ApplicationLoader (classes3/org/telegram/messenger/ᢙ.smali): hook OnionBoot.init(this) at END of onCreate()V
    p_al = os.path.join(WORK, "_smali_classes3", "org", "telegram", "messenger", "ᢙ.smali")
    txt = open(p_al, encoding="utf-8").read()
    # Ensure it is NOT right after super.onCreate(), and IS right after invoke-virtual {p0}, Lorg/telegram/messenger/ᢙ;->ᇷ()V
    early_hook = (
        "    invoke-super {p0}, Landroid/app/Application;->onCreate()V\n\n"
        "    invoke-static {p0}, Lcom/oniongram/OnionBoot;->init(Landroid/content/Context;)V"
    )
    if early_hook in txt:
        txt = txt.replace(early_hook, "    invoke-super {p0}, Landroid/app/Application;->onCreate()V", 1)
    if "OnionBoot;->init" not in txt:
        end_anchor = "    invoke-virtual {p0}, Lorg/telegram/messenger/ᢙ;->ᇷ()V"
        assert end_anchor in txt, "ApplicationLoader.onCreate end anchor missing!"
        txt = txt.replace(
            end_anchor,
            end_anchor + "\n\n    invoke-static {p0}, Lcom/oniongram/OnionBoot;->init(Landroid/content/Context;)V",
            1,
        )
        open(p_al, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram ApplicationLoader.onCreate (end-of-onCreate OnionBoot.init)")
    else:
        open(p_al, "w", encoding="utf-8", newline="\n").write(txt)
        print("[SKIP] ApplicationLoader already patched at end of onCreate")

    # 2. LiteMode (classes3/org/telegram/messenger/㪼.smali): force FLAG_LIQUID_GLASS & FLAG_CHAT_BLUR ON!
    p_lm = os.path.join(WORK, "_smali_classes3", "org", "telegram", "messenger", "㪼.smali")
    txt = open(p_lm, encoding="utf-8").read()
    if "isLiquidGlassForced" not in txt:
        old = """.method public static Ǩ(I)Z
    .registers 3

    .line 1
    const/16 v0, 0x40"""
        new = """.method public static Ǩ(I)Z
    .registers 3

    const/4 v1, 0x1

    const/high16 v0, 0x40000

    if-eq p0, v0, :cond_onion_lg

    const/16 v0, 0x100

    if-ne p0, v0, :cond_onion_norm

    :cond_onion_lg
    invoke-static {}, Lcom/oniongram/OnionBoot;->isLiquidGlassForced()Z

    move-result v0

    if-eqz v0, :cond_onion_norm

    return v1

    :cond_onion_norm
    .line 1
    const/16 v0, 0x40"""
        assert old in txt, "CherryGram LiteMode.Ǩ anchor missing!"
        txt = txt.replace(old, new, 1)
        open(p_lm, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram LiteMode (Liquid Glass stays ON at low battery)")
    else:
        print("[SKIP] LiteMode already patched")

    # 3. BlurredBackgroundProviderImpl (classes5/㬑.smali): checkBlurEnabled + true translucent glass alphas
    p_bp = os.path.join(WORK, "_smali_classes5", "㬑.smali")
    txt = open(p_bp, encoding="utf-8").read()
    if "isLiquidGlassForced" not in txt:
        old = """.method public static 㸣(ILorg/telegram/ui/ActionBar/ᄌ$㘖;)Z
    .registers 5

    .line 1
    if-eqz p1, :cond_7"""
        new = """.method public static 㸣(ILorg/telegram/ui/ActionBar/ᄌ$㘖;)Z
    .registers 5

    invoke-static {}, Lcom/oniongram/OnionBoot;->isLiquidGlassForced()Z

    move-result v0

    if-eqz v0, :cond_onion_chk

    const/4 v0, 0x1

    return v0

    :cond_onion_chk
    .line 1
    if-eqz p1, :cond_7"""
        assert old in txt, "CherryGram BlurredBackgroundProviderImpl.㸣 anchor missing!"
        txt = txt.replace(old, new, 1)

        def tune_glass_method(m):
            body = m.group(0)
            if "0x40000" in body or "Lorg/telegram/messenger/㪼;->Ǩ(I)Z" in body:
                body = body.replace("0x3f59999a    # 0.85f", "0x3f0f5c29    # 0.56f")
                body = body.replace("0x3f428f5c    # 0.76f", "0x3f0a3d71    # 0.54f")
                body = body.replace("0x3f533333    # 0.825f", "0x3f147ae1    # 0.58f")
            body = body.replace("const v0, 0x20ffffff", "const v0, 0x3cffffff")
            body = body.replace("const v0, 0x14ffffff", "const v0, 0x22ffffff")
            return body

        txt = re.sub(r"\.method[^\n]+.*?\.end method", tune_glass_method, txt, flags=re.S)
        open(p_bp, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram BlurredBackgroundProviderImpl (translucent Liquid Glass + glare)")
    else:
        print("[SKIP] BlurredBackgroundProviderImpl already patched")

    # 4. Switch (classes5/org/telegram/ui/Components/Switch.smali): iOS 26 Liquid Glass spring switches!
    p_sw = os.path.join(WORK, "_smali_classes5", "org", "telegram", "ui", "Components", "Switch.smali")
    txt = open(p_sw, encoding="utf-8").read()
    if "OnionIosSwitchRenderer" not in txt:
        old_att = """.method public onAttachedToWindow()V
    .registers 2

    .line 1
    invoke-super {p0}, Landroid/view/View;->onAttachedToWindow()V"""
        new_att = """.method public onAttachedToWindow()V
    .registers 2

    .line 1
    invoke-super {p0}, Landroid/view/View;->onAttachedToWindow()V

    invoke-static {p0}, Lcom/oniongram/ui/OnionIosSwitchRenderer;->prepareParentClip(Landroid/view/View;)V"""
        assert old_att in txt, "CherryGram Switch.onAttachedToWindow anchor missing!"
        txt = txt.replace(old_att, new_att, 1)

        old_draw = """.method public onDraw(Landroid/graphics/Canvas;)V
    .registers 36

    .line 1
    move-object/from16 v0, p0

    .line 2
    .line 3
    move-object/from16 v1, p1

    .line 4
    .line 5
    invoke-virtual {v0}, Landroid/view/View;->getVisibility()I

    .line 6
    .line 7
    .line 8
    move-result v2

    .line 9
    if-nez v2, :cond_524"""
        new_draw = """.method public onDraw(Landroid/graphics/Canvas;)V
    .registers 36

    .line 1
    move-object/from16 v0, p0

    .line 2
    .line 3
    move-object/from16 v1, p1

    .line 4
    .line 5
    invoke-virtual {v0}, Landroid/view/View;->getVisibility()I

    .line 6
    .line 7
    .line 8
    move-result v2

    .line 9
    if-nez v2, :cond_524

    invoke-static {v0, v1}, Lcom/oniongram/ui/OnionIosSwitchRenderer;->drawTelegramSwitch(Landroid/view/View;Landroid/graphics/Canvas;)Z

    move-result v2

    if-eqz v2, :cond_onion_sw_fb

    return-void

    :cond_onion_sw_fb"""
        assert old_draw in txt, "CherryGram Switch.onDraw anchor missing!"
        txt = txt.replace(old_draw, new_draw, 1)
        open(p_sw, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram Switch -> iOS 26 Liquid Glass spring toggle")
    else:
        print("[SKIP] Switch already patched")

    # 5. ActionBarPopupWindowLayout (classes4): Liquid Glass 3-dots popup menus!
    p_pop = os.path.join(WORK, "_smali_classes4", "org", "telegram", "ui", "ActionBar", "ActionBarPopupWindow$ActionBarPopupWindowLayout.smali")
    txt = open(p_pop, encoding="utf-8").read()
    if "OnionPopupGlassHelper" not in txt:
        method_add = """
.method public onAttachedToWindow()V
    .registers 2

    invoke-super {p0}, Landroid/view/View;->onAttachedToWindow()V

    invoke-static {p0}, Lcom/oniongram/ui/OnionPopupGlassHelper;->onPopupAttached(Landroid/view/View;)V

    return-void
.end method
"""
        txt = txt.rstrip() + "\n" + method_add
        open(p_pop, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram ActionBarPopupWindowLayout -> Liquid Glass popups")
    else:
        print("[SKIP] ActionBarPopupWindowLayout already patched")

    # 6. ProfileActivity$Ო (TopView, classes4): custom profile photo + custom bg color + animated particles!
    p_tv = os.path.join(WORK, "_smali_classes4", "org", "telegram", "ui", "ProfileActivity$Ო.smali")
    txt = open(p_tv, encoding="utf-8").read()
    if "OnionProfileBackdrop" not in txt:
        m = re.search(r"(\.method public onDraw\(Landroid/graphics/Canvas;\)V.*?)(    return-void\s*(?:\n\s*\.line \d+\s*)*\.end method)", txt, re.S)
        assert m, "ProfileActivity$Ო.onDraw return-void not found!"
        inject = (
            "    move-object/from16 v0, p0\n"
            "    move-object/from16 v1, p1\n"
            "    invoke-static {v0, v1}, Lcom/oniongram/ui/OnionProfileBackdrop;->drawOnProfileTopView(Ljava/lang/Object;Landroid/graphics/Canvas;)V\n\n"
        )
        txt = txt[: m.start(2)] + inject + txt[m.start(2) :]
        open(p_tv, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherryGram ProfileActivity$Ო.onDraw -> OnionProfileBackdrop (Photo + Color + FX)")
    else:
        print("[SKIP] ProfileActivity TopView already patched")

    # 7. CherrygramCoreConfig (classes6): disable anti-tamper proxy blackhole, OTA, & signature sabotage!
    # NOTE: In CherryGram, checkContent == FALSE (0) means CLEAN/OFFICIAL! TRUE (1) triggers RFC5737 IP blackhole!
    p_cc = os.path.join(WORK, "_smali_classes6", "uz", "unnarsx", "cherrygram", "core", "configs", "CherrygramCoreConfig.smali")
    txt = open(p_cc, encoding="utf-8").read()
    if "# onion_clean_tamper_v2" not in txt:
        ret_false_inst = "    .registers 2\n    # onion_clean_tamper_v2\n    const/4 v0, 0x0\n    return v0"
        ret_false_stat = "    .registers 1\n    # onion_clean_tamper_v2\n    const/4 v0, 0x0\n    return v0"
        for hdr in (
            ".method public final getCheckContent()Z",
            ".method public final getCheck_signature()Z",
            ".method public final getValidate_signature()Z",
            ".method public final getSignatureUnknown()Z",
            ".method public final getForceFound()Z",
            ".method public final getAutoOTA()Z",
            ".method public final getCgBrandedScreenshots()Z",
        ):
            txt = replace_smali_method_body(txt, hdr, ret_false_inst)
        txt = replace_smali_method_body(txt, ".method public static final isPlayStoreBuild()Z", ret_false_stat)

        for hdr, regs in (
            (".method public static final setCheckContentEnabled()V", 1),
            (".method public static final setCheckSignature()V", 1),
            (".method public static final setValidateSignature()V", 1),
            (".method public static final setSignatureUnknown()V", 1),
            (".method public static ⶻ()V", 1),
            (".method public static final setCertDiagnostics(IIIILjava/lang/String;IJJLjava/lang/String;)V", 13),
            (".method public final setCheckContent(Z)V", 2),
            (".method public final setCheck_signature(Z)V", 2),
            (".method public final setValidate_signature(Z)V", 2),
            (".method public final setForceFound(Z)V", 2),
        ):
            txt = replace_smali_method_body(txt, hdr, f"    .registers {regs}\n    return-void")
        open(p_cc, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherrygramCoreConfig (tamper flags forced FALSE = clean, OTA disabled)")
    else:
        print("[SKIP] CherrygramCoreConfig already patched")

    # 8. CherrygramFirebaseConfig & FirebaseCrashlyticsHelper (classes6): disable AdsGram, remote commands & telemetry!
    p_fc = os.path.join(WORK, "_smali_classes6", "uz", "unnarsx", "cherrygram", "core", "configs", "CherrygramFirebaseConfig.smali")
    txt = open(p_fc, encoding="utf-8").read()
    if "# onion_no_ads" not in txt:
        ret_false_inst = "    .registers 2\n    # onion_no_ads\n    const/4 v0, 0x0\n    return v0"
        for hdr in (
            ".method public final getAlwaysShowAdsGramInChats()Z",
            ".method public final getShowAdsInPlayStoreBuilds()Z",
            ".method public final getShowAdsRandomly()Z",
            ".method public final getShowAdsScreenInSettings()Z",
            ".method public final getShowProxyInSettings()Z",
            ".method public final getAllow_CommandsListener()Z",
        ):
            txt = replace_smali_method_body(txt, hdr, ret_false_inst)
        txt = replace_smali_method_body(txt, ".method public final init()V", "    .registers 2\n    return-void")
        open(p_fc, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CherrygramFirebaseConfig (AdsGram & remote config disabled)")

    p_fch = os.path.join(WORK, "_smali_classes6", "uz", "unnarsx", "cherrygram", "core", "firebase", "crashlytics", "FirebaseCrashlyticsHelper.smali")
    txt = open(p_fch, encoding="utf-8").read()
    if "# onion_no_crashlytics" not in txt:
        for hdr, regs in (
            (".method public final ข(Landroid/content/Context;Ljava/lang/Throwable;)V", 3),
            (".method public final Ǩ(Ljava/lang/Throwable;)V", 2),
            (".method public final 㕐(Landroid/content/Context;J)V", 5),
            (".method public final 㖹()V", 2),
            (".method public final 㶟(Lorg/telegram/tgnet/TLRPC$User;)V", 2),
            (".method public final ⵅ(JLjava/lang/String;ILjava/lang/String;)V", 7),
        ):
            txt = replace_smali_method_body(txt, hdr, f"    .registers {regs}\n    # onion_no_crashlytics\n    return-void")
        open(p_fch, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched FirebaseCrashlyticsHelper (CherryGram telemetry disabled)")

    # 9. CGPreferencesEntry (classes6): ONE UNIFIED "Настройки onionGram" (version 4.0.0)!
    p_cg = os.path.join(WORK, "_smali_classes6", "uz", "unnarsx", "cherrygram", "preferences", "CGPreferencesEntry.smali")
    txt = open(p_cg, encoding="utf-8").read()
    if "OnionCherryBridge" not in txt:
        old_title = """.method public getTitle()Ljava/lang/CharSequence;
    .registers 2

    .line 1
    sget-object p0, Lvg0;->ⶻ:Lvg0;

    .line 2
    .line 3
    const-string v0, "main_preferences_screen"

    .line 4
    .line 5
    invoke-virtual {p0, v0}, Lvg0;->㒱(Ljava/lang/String;)V

    .line 6
    .line 7
    .line 8
    sget p0, Lm9a;->Ꮕ:I

    .line 9
    .line 10
    invoke-static {p0}, Lorg/telegram/messenger/ና;->ᛦ(I)Ljava/lang/String;

    .line 11
    .line 12
    .line 13
    move-result-object p0

    .line 14
    return-object p0"""
        new_title = """.method public getTitle()Ljava/lang/CharSequence;
    .registers 2

    const-string p0, "Настройки onionGram"

    return-object p0"""
        assert old_title in txt, "CGPreferencesEntry.getTitle anchor missing!"
        txt = txt.replace(old_title, new_title, 1)

        old_fill_top = """    :cond_a
    sget p2, Lm9a;->ᣀ:I"""
        new_fill_top = """    :cond_a
    invoke-static {p0, p1}, Lcom/oniongram/ui/OnionCherryBridge;->addTopOnionItems(Ljava/lang/Object;Ljava/util/ArrayList;)V

    sget p2, Lm9a;->ᣀ:I"""
        assert old_fill_top in txt, "CGPreferencesEntry.fillItems :cond_a anchor missing!"
        txt = txt.replace(old_fill_top, new_fill_top, 1)

        # Replace CherryGram's Donate / Alternative Support / Promo Proxy tail in fillItems with OnionCherryBridge.addBottomOnionLinks!
        m_tail = re.search(
            r'(\s*const-string v0, "about".*?invoke-virtual \{p1, p2\}, Ljava/util/ArrayList;->add\(Ljava/lang/Object;\)Z\r?\n)(.*?)(\r?\n\.end method)',
            txt,
            re.S,
        )
        assert m_tail, "CGPreferencesEntry.fillItems 'about' tail anchor missing!"
        txt = (
            txt[: m_tail.start(2)]
            + "\n    invoke-static {p0, p1}, Lcom/oniongram/ui/OnionCherryBridge;->addBottomOnionLinks(Ljava/lang/Object;Ljava/util/ArrayList;)V\n\n    return-void"
            + txt[m_tail.start(3) :]
        )

        old_click = """    :cond_3d
    iget p1, p1, Lorg/telegram/ui/Components/ᶋ;->id:I"""
        new_click = """    :cond_3d
    iget p1, p1, Lorg/telegram/ui/Components/ᶋ;->id:I

    invoke-static {p0, p1}, Lcom/oniongram/ui/OnionCherryBridge;->handleOnionClick(Ljava/lang/Object;I)Z

    move-result p2

    if-eqz p2, :cond_onion_cg_next

    return-void

    :cond_onion_cg_next"""
        assert old_click in txt, "CGPreferencesEntry.onClick :cond_3d anchor missing!"
        txt = txt.replace(old_click, new_click, 1)

        open(p_cg, "w", encoding="utf-8", newline="\n").write(txt)
        print("[OK] Patched CGPreferencesEntry -> Unified «Настройки onionGram 4.0.0» (CherryGram Donate tail removed)")
    else:
        print("[SKIP] CGPreferencesEntry already patched")

    # 10. STRICT const-string-ONLY display literal rebranding in _smali_classes6 (NEVER touches class/method/field descriptors!)
    exact_string_map = {
        "@cherrygram_official": "@onion_gramm",
        "https://t.me/CherrygramSupport": "https://t.me/oniongramchat",
        "https://t.me/CherrygramAPKs": "https://t.me/onion_gramm",
        "https://t.me/CherrygramBetaAPKs": "https://t.me/onion_gramm",
        "https://t.me/cherrygram": "https://t.me/onion_gramm",
        "https://github.com/arsLan4k1390/Cherrygram": "https://github.com/nepka-code/OnionGram",
        "CherrygramAPKs": "onion_gramm",
        "CherrygramBetaAPKs": "onion_gramm",
        "CherrygramSupport": "oniongramchat",
        "CherrygramOfftopic": "oniongramchat",
        "Updates: @CherrygramAPKs": "Updates: @onion_gramm",
        "* Cherrygram\\'s feature.": "* Функция onionGram.",
        "Cherrygram, Abu-Dhabi": "onionGram",
        "Not a Cherrygram backup": "Not an onionGram backup",
        "Cherrygram": "onionGram",
        "Cherrygram Beta": "onionGram 4.0.0",
        "Cherrygram Dev": "onionGram 4.0.0",
        "Cherrygram Premium": "onionGram 4.0.0",
        "CherryCam": "onionCam",
        " // W.I.P": "",
    }
    const_re = re.compile(r'^(\s*const-string(?:/jumbo)?\s+[vp]\d+,\s*")([^"]*)("\s*)$')
    str_patched = 0
    for r, _, fs in os.walk(os.path.join(WORK, "_smali_classes6")):
        for fn in fs:
            if not fn.endswith(".smali"):
                continue
            fp = os.path.join(r, fn)
            lines = open(fp, encoding="utf-8").read().splitlines()
            dirty = False
            for idx, ln in enumerate(lines):
                m = const_re.match(ln)
                if m and m.group(2) in exact_string_map:
                    lines[idx] = m.group(1) + exact_string_map[m.group(2)] + m.group(3)
                    dirty = True
                    str_patched += 1
            if dirty:
                open(fp, "w", encoding="utf-8", newline="\n").write("\n".join(lines) + "\n")
    print(f"[OK] Safely rebranded {str_patched} exact const-string display literals in _smali_classes6 (0 descriptor edits)")


def patch_merged_resources_and_manifest():
    merged = os.path.join(WORK, "_merged_apktool")

    # 1. Register all onionGram activities & disable Firebase analytics in AndroidManifest.xml
    man_path = os.path.join(merged, "AndroidManifest.xml")
    man = open(man_path, encoding="utf-8").read()
    man = man.replace(
        '<meta-data android:name="firebase_analytics_collection_deactivated" android:value="false"/>',
        '<meta-data android:name="firebase_analytics_collection_deactivated" android:value="true"/>',
    )
    man = man.replace(
        '<meta-data android:name="google_analytics_adid_collection_enabled" android:value="true"/>',
        '<meta-data android:name="google_analytics_adid_collection_enabled" android:value="false"/>',
    )
    activities_xml = """        <activity android:exported="false" android:name="com.oniongram.ui.OnionGramPreferencesActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar" android:windowSoftInputMode="adjustResize"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionHostActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar" android:windowSoftInputMode="adjustResize"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionProfilePhotoPickerActivity" android:theme="@android:style/Theme.Translucent.NoTitleBar"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionDossierActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionToolsActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>
        <activity android:exported="false" android:name="com.oniongram.browser.OnionBrowserActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionEmergencyActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>
        <activity android:exported="false" android:name="com.oniongram.ui.OnionEmergencyChatActivity" android:theme="@android:style/Theme.DeviceDefault.NoActionBar"/>
"""
    if "com.oniongram.ui.OnionGramPreferencesActivity" not in man:
        man = man.replace("</application>", activities_xml + "    </application>", 1)
    open(man_path, "w", encoding="utf-8", newline="\n").write(man)
    print("[OK] Updated AndroidManifest.xml (activities registered, analytics deactivated)")

    # 2. Rebrand strings.xml -> onionGram
    for sp in glob.glob(os.path.join(merged, "res", "values*", "strings.xml")):
        s = open(sp, encoding="utf-8").read()
        s2 = s.replace("Cherrygram", "onionGram").replace("CherryGram", "onionGram")
        if s2 != s:
            open(sp, "w", encoding="utf-8", newline="\n").write(s2)
    print("[OK] Rebranded values*/strings.xml -> onionGram")

    # 3. Rebrand all assets/localization_*.bin -> onionGram
    loc_patched = 0
    for lp in glob.glob(os.path.join(merged, "assets", "localization_*.bin")):
        raw = open(lp, "rb").read()
        raw2, cnt = patch_locbin(raw)
        if cnt > 0:
            open(lp, "wb").write(raw2)
            loc_patched += cnt
    print(f"[OK] Rebranded {loc_patched} localization_*.bin entries -> onionGram")

    # 4. REMOVE LOADING / SPLASH SCREEN COMPLETELY («убери вообще экран загрузки»)!
    # 4a. splash_screen_duration = 0
    int_xml = os.path.join(merged, "res", "values", "integers.xml")
    if os.path.exists(int_xml):
        it = open(int_xml, encoding="utf-8").read()
        it = re.sub(r'(<integer name="splash_screen_duration">)\d+(</integer>)', r"\g<1>0\g<2>", it)
        open(int_xml, "w", encoding="utf-8", newline="\n").write(it)

    # 4b. Unify all splash background colors to seamless dark #ff0f0f12 (no white flash!)
    for cp in (
        os.path.join(merged, "res", "values", "colors.xml"),
        os.path.join(merged, "res", "values-night", "colors.xml"),
        os.path.join(merged, "res", "values-v31", "colors.xml"),
    ):
        if os.path.exists(cp):
            ct = open(cp, encoding="utf-8").read()
            for cname in (
                "cg_splash_background",
                "cg_splash_navigation_bar",
                "cg_splash_background_light",
                "cg_splash_background_night",
            ):
                ct = re.sub(rf'(<color name="{cname}">)[^<]+(</color>)', r"\g<1>#ff0f0f12\g<2>", ct)
            open(cp, "w", encoding="utf-8", newline="\n").write(ct)

    # 4c. Make cg_splash_static* and ALL 22 drawable-v31/cg_splash_animated*.xml invisible/solid (NO ICON AT ALL!)
    solid_dark_shape = '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#ff0f0f12" /></shape>\n'
    transparent_shape = '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#00000000" /></shape>\n'
    for dp in (
        os.path.join(merged, "res", "drawable", "cg_splash_static.xml"),
        os.path.join(merged, "res", "drawable", "cg_splash_static_background.xml"),
    ):
        if os.path.exists(dp):
            open(dp, "w", encoding="utf-8", newline="\n").write(solid_dark_shape)
    fg_static = os.path.join(merged, "res", "drawable", "cg_splash_static_foreground.xml")
    if os.path.exists(fg_static):
        open(fg_static, "w", encoding="utf-8", newline="\n").write(transparent_shape)

    v31_dir = os.path.join(merged, "res", "drawable-v31")
    if os.path.isdir(v31_dir):
        for fn in os.listdir(v31_dir):
            if fn.startswith("cg_splash_animated") and fn.endswith(".xml") and not fn.startswith("$"):
                open(os.path.join(v31_dir, fn), "w", encoding="utf-8", newline="\n").write(transparent_shape)

    # 4d. Strip splash icon & duration from Theme.TMessages.Start and all Theme.CG.Splash.* across all values*/styles.xml
    for st_rel in (
        os.path.join("values", "styles.xml"),
        os.path.join("values-night", "styles.xml"),
        os.path.join("values-v29", "styles.xml"),
        os.path.join("values-night-v29", "styles.xml"),
        os.path.join("values-v31", "styles.xml"),
        os.path.join("values-night-v31", "styles.xml"),
    ):
        sp = os.path.join(merged, "res", st_rel)
        if not os.path.exists(sp):
            continue
        st = open(sp, encoding="utf-8").read()

        def patch_splash_style(m):
            blk = m.group(0)
            blk = re.sub(
                r'(<item name="android:colorBackground">)[^<]+(</item>)',
                r"\g<1>@color/cg_splash_background\g<2>",
                blk,
            )
            blk = re.sub(
                r'(<item name="android:windowBackground">)[^<]+(</item>)',
                r"\g<1>@color/cg_splash_background\g<2>",
                blk,
            )
            blk = re.sub(
                r'(<item name="android:windowSplashScreenBackground">)[^<]+(</item>)',
                r"\g<1>@color/cg_splash_background\g<2>",
                blk,
            )
            blk = re.sub(
                r'(<item name="android:windowSplashScreenAnimatedIcon">)[^<]+(</item>)',
                r"\g<1>@drawable/cg_splash_static_foreground\g<2>",
                blk,
            )
            blk = re.sub(
                r'(<item name="android:windowSplashScreenAnimationDuration">)[^<]+(</item>)',
                r"\g<1>0\g<2>",
                blk,
            )
            return blk

        st = re.sub(r'<style name="Theme\.(?:TMessages\.Start|CG\.Splash\.[^"]+)"[^>]*>.*?</style>', patch_splash_style, st, flags=re.S)
        open(sp, "w", encoding="utf-8", newline="\n").write(st)
    print("[OK] Completely removed splash / loading screen across Android 7..16 (0ms, transparent icon, dark bg)")

    # 5. Replace ALL launcher icons (default + all aliases + ic_launcher_dr) with textured onionGram cover (0 ID shifts!)
    if os.path.exists(COVER_PNG):
        base_img = Image.open(COVER_PNG).convert("RGBA")
        sizes = {
            "mipmap-mdpi": 48,
            "mipmap-hdpi": 72,
            "mipmap-xhdpi": 96,
            "mipmap-xxhdpi": 144,
            "mipmap-xxxhdpi": 192,
        }
        for folder, sz in sizes.items():
            d = os.path.join(merged, "res", folder)
            if os.path.isdir(d):
                resized = base_img.resize((sz, sz), Image.LANCZOS)
                for fn in os.listdir(d):
                    tp = os.path.join(d, fn)
                    if fn.endswith(".webp"):
                        resized.save(tp, "WEBP", quality=95)
                    elif fn.endswith(".png"):
                        resized.save(tp, "PNG")
        dr_icon = os.path.join(merged, "res", "drawable-xxhdpi", "ic_launcher_dr.webp")
        if os.path.exists(dr_icon):
            base_img.resize((144, 144), Image.LANCZOS).save(dr_icon, "WEBP", quality=95)

        anydpi_dir = os.path.join(merged, "res", "mipmap-anydpi-v26")
        if os.path.isdir(anydpi_dir):
            # Remove default icon_launcher_cherry.xml so Android uses crisp raster mipmap-*/icon_launcher_cherry.webp
            default_any = os.path.join(anydpi_dir, "icon_launcher_cherry.xml")
            if os.path.exists(default_any):
                os.remove(default_any)
            # Point all remaining alias adaptive icons to @mipmap/icon_launcher_cherry (preserving every public.xml ID!)
            adaptive_onion = (
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@color/cg_splash_background" />\n'
                '    <foreground android:drawable="@mipmap/icon_launcher_cherry" />\n'
                "</adaptive-icon>\n"
            )
            for fn in os.listdir(anydpi_dir):
                if fn.endswith(".xml"):
                    open(os.path.join(anydpi_dir, fn), "w", encoding="utf-8", newline="\n").write(adaptive_onion)

        extra_png = os.path.join(merged, "res", "drawable-xxhdpi", "onion_launcher_cover.png")
        if os.path.exists(extra_png):
            os.remove(extra_png)
        print("[OK] Replaced all default + alias launcher icons with onionGram cover (0 ID shifts)")

    # 6. Bundle all 21 Bob 3D studio assets under assets/onion_3d/
    dst_3d = os.path.join(merged, "assets", "onion_3d")
    os.makedirs(dst_3d, exist_ok=True)
    cnt3d = 0
    for fn in sorted(os.listdir(BOB3D_DIR)):
        if fn.lower().endswith((".png", ".webp")):
            shutil.copy2(os.path.join(BOB3D_DIR, fn), os.path.join(dst_3d, fn))
            cnt3d += 1
    print(f"[OK] Bundled {cnt3d} Bob 3D studio PNG/WebP assets into assets/onion_3d/")


def is_valid_dex(path):
    try:
        sz = os.path.getsize(path)
        if sz < 112:
            return False
        hdr = open(path, "rb").read(40)
        if not hdr.startswith(b"dex\n0"):
            return False
        declared = struct.unpack_from("<I", hdr, 32)[0]
        return declared == sz
    except Exception:
        return False


def compile_classes8_dex():
    t0 = time.time()
    out_cls = os.path.join(WORK, "_classes8_cls")
    out_dex = os.path.join(WORK, "_classes8_dex")
    dex_path = os.path.join(out_dex, "classes.dex")
    java_files = [
        f
        for f in sorted(glob.glob(os.path.join(OLD_ROOT, "src", "main", "java", "**", "*.java"), recursive=True))
        if os.path.basename(f) not in EXCLUDED_JAVA
    ]
    latest_java = max(os.path.getmtime(f) for f in java_files)
    if is_valid_dex(dex_path) and os.path.getmtime(dex_path) >= latest_java:
        print(f"[SKIP] classes8.dex cached ({os.path.getsize(dex_path):,} B)")
        return dex_path
    for d in (out_cls, out_dex):
        if os.path.exists(d):
            shutil.rmtree(d)
        os.makedirs(d, exist_ok=True)

    print(f"[INFO] Compiling {len(java_files)} CherryGram-compatible onionGram Java files...")
    cmd_ecj = [
        JAVA, "-jar", ECJ_JAR,
        "-encoding", "UTF-8", "-1.8", "-nowarn",
        "-classpath", ANDROID_JAR,
        "-d", out_cls,
    ] + java_files
    r1 = subprocess.run(cmd_ecj, capture_output=True, text=True)
    if r1.returncode != 0:
        raise RuntimeError(f"ECJ failed:\n{r1.stdout}\n{r1.stderr}")

    class_files = sorted(glob.glob(os.path.join(out_cls, "**", "*.class"), recursive=True))
    cmd_d8 = [
        JAVA, "-cp", R8_JAR, "com.android.tools.r8.D8",
        "--min-api", "24",
        "--lib", ANDROID_JAR,
        "--output", out_dex,
    ] + class_files
    r2 = subprocess.run(cmd_d8, capture_output=True, text=True)
    if r2.returncode != 0:
        raise RuntimeError(f"D8 failed:\n{r2.stdout}\n{r2.stderr}")

    print(f"[OK] Compiled {len(java_files)} Java -> {len(class_files)} classes -> classes8.dex ({os.path.getsize(dex_path):,} B) in {time.time()-t0:.1f}s")
    return dex_path


def latest_mtime(folder):
    latest = 0.0
    for r, _, fs in os.walk(folder):
        for fn in fs:
            if fn.endswith(".smali"):
                mt = os.path.getmtime(os.path.join(r, fn))
                if mt > latest:
                    latest = mt
    return latest


def assemble_one(job):
    smali_dir, out_dex, heap = job
    t0 = time.time()
    if is_valid_dex(out_dex) and os.path.getmtime(out_dex) >= latest_mtime(smali_dir):
        return os.path.basename(out_dex), os.path.getsize(out_dex), 0.0
    if os.path.exists(out_dex):
        os.remove(out_dex)
    tmp_dex = out_dex + ".tmp"
    if os.path.exists(tmp_dex):
        os.remove(tmp_dex)
    cmd = [JAVA, f"-Xmx{heap}", "-jar", SMALI_JAR, "a", "-a", "24", smali_dir, "-o", tmp_dex]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0 or not is_valid_dex(tmp_dex):
        raise RuntimeError(f"smali failed for {smali_dir}:\n{r.stdout}\n{r.stderr}")
    os.replace(tmp_dex, out_dex)
    return os.path.basename(out_dex), os.path.getsize(out_dex), time.time() - t0


def assemble_patched_dexes():
    dex_out = os.path.join(WORK, "_built_dex")
    os.makedirs(dex_out, exist_ok=True)
    jobs = [
        (os.path.join(WORK, "_smali_classes3"), os.path.join(dex_out, "classes3.dex"), "2048m"),
        (os.path.join(WORK, "_smali_classes4"), os.path.join(dex_out, "classes4.dex"), "2048m"),
        (os.path.join(WORK, "_smali_classes5"), os.path.join(dex_out, "classes5.dex"), "2048m"),
        (os.path.join(WORK, "_smali_classes6"), os.path.join(dex_out, "classes6.dex"), "1536m"),
        (os.path.join(WORK, "_smali_classes9"), os.path.join(dex_out, "classes9.dex"), "1024m"),
    ]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        for name, sz, dt in pool.map(assemble_one, jobs):
            print(f"[OK] Assembled {name} ({sz:,} B) in {dt:.1f}s")
    return dex_out


def parse_dex_types_and_defs(data):
    str_size, str_off, type_size, type_off = struct.unpack_from("<IIII", data, 56)
    cls_size, cls_off = struct.unpack_from("<II", data, 96)

    def read_str(idx):
        s_off = struct.unpack_from("<I", data, str_off + idx * 4)[0]
        # skip ULEB128 utf16_size
        p = s_off
        while data[p] & 0x80:
            p += 1
        p += 1
        end = data.find(0, p)
        return data[p:end].decode("utf-8", "replace")

    types = [read_str(struct.unpack_from("<I", data, type_off + i * 4)[0]) for i in range(type_size)]
    defs = {types[struct.unpack_from("<I", data, cls_off + i * 32)[0]] for i in range(cls_size)}
    return types, defs


def verify_final_apk(apk_path):
    print(f"[VERIFY] Auditing DEX type resolution & packaging of {apk_path} ...")
    all_defs = set()
    dex_types = {}
    with zipfile.ZipFile(apk_path, "r") as zf:
        names = set(zf.namelist())
        assert "resources.arsc" in names, "resources.arsc missing!"
        arsc_info = zf.getinfo("resources.arsc")
        assert arsc_info.compress_type == zipfile.ZIP_STORED, "resources.arsc MUST be ZIP_STORED for Android 11+!"
        so_files = [n for n in names if n.startswith("lib/arm64-v8a/") and n.endswith(".so")]
        assert len(so_files) == 6, f"Expected 6 arm64-v8a .so files, got {len(so_files)}"
        assets_3d = [n for n in names if n.startswith("assets/onion_3d/")]
        assert len(assets_3d) >= 21, f"Expected >=21 3D assets, got {len(assets_3d)}"

        dex_names = sorted(n for n in names if re.match(r"^classes\d*\.dex$", n))
        for dn in dex_names:
            raw = zf.read(dn)
            assert b"onionGramCoreConfig" not in raw, f"CORRUPTED onionGramCoreConfig found in {dn}!"
            assert b"onionGramFirebaseConfig" not in raw, f"CORRUPTED onionGramFirebaseConfig found in {dn}!"
            types, defs = parse_dex_types_and_defs(raw)
            dex_types[dn] = types
            all_defs.update(defs)

    missing = []
    for dn, types in dex_types.items():
        for t in types:
            base_t = t.lstrip("[")
            if (base_t.startswith("Luz/unnarsx/") or base_t.startswith("Lcom/oniongram/")) and base_t not in all_defs:
                missing.append((dn, base_t))
    if missing:
        raise RuntimeError(f"BROKEN CLASS REFERENCES DETECTED: {missing[:20]}")
    print(f"[VERIFY OK] {len(dex_types)} DEX files, {len(all_defs):,} defined classes, 0 unresolved uz.unnarsx/com.oniongram refs, 6 native .so, {len(assets_3d)} 3D assets, resources.arsc STORED!")


def build_and_sign_apk(dex_dir, classes8_path):
    merged = os.path.join(WORK, "_merged_apktool")
    for n in ("classes3.dex", "classes4.dex", "classes5.dex", "classes6.dex", "classes9.dex"):
        shutil.copy2(os.path.join(dex_dir, n), os.path.join(merged, n))
    shutil.copy2(classes8_path, os.path.join(merged, "classes8.dex"))

    unsigned_apk = os.path.join(WORK, "_oniongram_v4_unsigned.apk")
    if os.path.exists(unsigned_apk):
        os.remove(unsigned_apk)

    t0 = time.time()
    r = subprocess.run([JAVA, "-Xmx2048m", "-jar", APKTOOL_JAR, "b", merged, "-o", unsigned_apk], capture_output=True, text=True)
    if r.returncode != 0:
        raise RuntimeError(f"apktool b failed:\n{r.stdout}\n{r.stderr}")
    print(f"[OK] apktool b built unsigned APK ({os.path.getsize(unsigned_apk):,} B) in {time.time()-t0:.1f}s")

    sign_dir = os.path.join(WORK, "_signed_v4")
    if os.path.exists(sign_dir):
        shutil.rmtree(sign_dir)
    os.makedirs(sign_dir, exist_ok=True)

    rs = subprocess.run([
        JAVA, "-jar", APKSIGNER_JAR,
        "--apks", unsigned_apk,
        "--out", sign_dir,
        "--ks", KEYSTORE,
        "--ksAlias", "oniongram",
        "--ksPass", "oniongram123",
        "--ksKeyPass", "oniongram123",
    ], capture_output=True, text=True)
    print(rs.stdout[-1200:])
    if rs.returncode != 0:
        raise RuntimeError(f"uber-apk-signer failed:\n{rs.stdout}\n{rs.stderr}")

    signed_files = [os.path.join(sign_dir, f) for f in os.listdir(sign_dir) if f.endswith(".apk")]
    assert len(signed_files) == 1
    signed_apk = signed_files[0]

    verify_final_apk(signed_apk)

    for dst in (DESKTOP_ONIONGRAM, DESKTOP_V4, WORKSPACE_OUT):
        shutil.copy2(signed_apk, dst)
        print(f"[DELIVERED] {dst} ({os.path.getsize(dst):,} bytes)")
    os.remove(unsigned_apk)


if __name__ == "__main__":
    t_all = time.time()
    patch_cherry_smali()
    patch_merged_resources_and_manifest()
    c8 = compile_classes8_dex()
    dex_dir = assemble_patched_dexes()
    build_and_sign_apk(dex_dir, c8)
    print(f"=== ONIONGRAM 4.0.0 (CHERRYGRAM 13.4.6 UNIFIED) BUILT & VERIFIED IN {time.time()-t_all:.1f}s ===")
