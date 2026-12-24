# onionGram 3.0.0 for Android

Open-source custom Telegram client based on exteraGram / AyuGram with interactive 360° 3D badges, channel reposts with cross-user sync, animated profile backdrops, native Liquid Glass UI, and whitelist-bypass `onionRouter`.

![onionGram 3.0.0](docs/v3.0.0/01_onionGram_3.0.0_Hero.png)

## What's New in v3.0.0
- **Interactive 360° 3D Badges**:
  - **Swifft** (original account / admin), **Spark** (official Spark channels & bots), **Support** (official onionGram support, unnumbered), **Nova** (premium supporter via `@Lixce`), plus **6 free numbered 3D badges** (Snowflake, Star, Crystal, Bolt, Moon, Flame).
  - Spin any 3D model 360° with touch drag & inertia inside the badge sheet or via the **3D Showcase** in Settings.
  - Displayed in profiles, chat/channel headers, and the dialog list, synced across all `onionGram` users.
- **Channel Reposts & Cross-User Sync**:
  - Dedicated **Reposts** tab in profiles with real Telegram-style message bubbles.
  - Live repost counter badges directly on channel posts and contacts-only reposters sheet.
  - Privacy controls (`Everyone / Contacts / Nobody`) inside Telegram Privacy settings.
- **Animated Profile Backdrops & Native Settings**:
  - 5 smooth 60fps profile header backdrops (`Stardust`, `Winter Snow`, `Aurora`, `Nebula`, `Cyber Stream`), synced across `onionGram` users.
  - Native `BasePreferencesActivity` settings architecture, in-app update notifications, and built-in crash diagnostics.
- **Upgraded `onionRouter` (Whitelist Bypass & Wi-Fi ↔ 4G Auto-Switch)**:
  - Whitelist bypass mode with 6-segment TLS ClientHello DPI splitting, port-443 priority, 24 trusted SNI domains, 8 CDN feeds, real ping verification, and automatic Wi-Fi ↔ 4G failover.

## Download
Grab the latest signed Android APK from **[GitHub Releases](https://github.com/nepka-code/OnionGram/releases/latest)**.

## Links
- Official Channel: https://t.me/onion_gramm
- Community Chat: https://t.me/oniongramchat

## License
GNU General Public License v3.0 (GPL-3.0).
