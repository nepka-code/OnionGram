# -*- mode: python ; coding: utf-8 -*-


a = Analysis(
    ['C:/Users/23/Desktop/tdata/data/default-workspace/oniongram-android/onionhub/onionhub_all_in_one.py'],
    pathex=['C:/Users/23/Desktop/tdata/data/default-workspace/oniongram-android/onionresh-server'],
    binaries=[],
    datas=[],
    hiddenimports=['server', 'uvicorn.logging', 'uvicorn.loops.auto', 'uvicorn.protocols.http.auto', 'uvicorn.protocols.websockets.auto', 'uvicorn.lifespan.on', 'websockets.legacy', 'websockets.legacy.server'],
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=[],
    noarchive=False,
    optimize=0,
)
pyz = PYZ(a.pure)

exe = EXE(
    pyz,
    a.scripts,
    a.binaries,
    a.datas,
    [],
    name='OnionHub',
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=True,
    upx_exclude=[],
    runtime_tmpdir=None,
    console=True,
    disable_windowed_traceback=False,
    argv_emulation=False,
    target_arch=None,
    codesign_identity=None,
    entitlements_file=None,
    icon=['C:/Users/23/Desktop/tdata/data/default-workspace/oniongram-android/onionhub/onionhub.ico'],
)
