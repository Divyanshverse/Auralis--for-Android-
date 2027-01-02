<div align="center">

# 🎵 Auralis

**A privacy-first, ad-free native Android music player crafted with Kotlin, Jetpack Compose & Media3 ExoPlayer.**

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Media3](https://img.shields.io/badge/Media3-ExoPlayer%201.5.1-FF6F00?style=for-the-badge)](https://developer.android.com/media/media3)
[![Build APK](https://github.com/Divyanshverse/Auralis--for-Android-/actions/workflows/build-apk.yml/badge.svg)](https://github.com/Divyanshverse/Auralis--for-Android-/actions/workflows/build-apk.yml)

<br/>

[![Download Latest APK](https://img.shields.io/badge/Download%20Latest%20APK-Auralis.apk-1DB954?style=for-the-badge&logo=android&logoColor=black)](https://github.com/Divyanshverse/Auralis--for-Android-/releases/latest/download/Auralis.apk)

*Full-length streaming • Offline downloads • Floating synced lyrics • Zero ads • On-device privacy*

</div>

---

## ✨ Why Auralis?

**Auralis** brings together a sleek dark Material 3 listening experience, a resilient multi-API music engine, intelligent local discovery, and rock-solid Media3 playback — all stored locally on your device with **no ads, no trackers, and no forced accounts**.

---

## 🚀 Key Features

| Category | Feature | Details |
| :--- | :--- | :--- |
| 🎧 **Playback Engine** | **Media3 ExoPlayer** | Seamless background playback via foreground `MediaSessionService`, lock-screen & notification controls |
| 🛡️ **Full-Track Guard** | **Silent Preview Swap** | Detects truncated/30s preview streams automatically and silently swaps to full-length verified tracks |
| 📝 **Synced Lyrics** | **Floating Live Lyrics** | 3-stage cascaded [LRCLIB](https://lrclib.net) fetcher with floating overlay, auto-scrolling, animated highlights & **Sync to Live** pill |
| 🎚️ **Audio Effects** | **Built-in Equalizer** | Native Android audio effects engine (`AudioEffectsEngine`) for custom sound tuning |
| 📥 **Offline Mode** | **Downloads & LRU Cache** | Save songs locally for offline playback plus bounded Media3 HTTP caching with live cache size tracking |
| 📂 **Local Audio** | **Device Music Scanner** | Browse and play your own on-device audio files alongside streamed tracks |
| 🔍 **Smart Search** | **300ms Debounced Search** | Exact-query search across Songs, Albums, Artists & Playlists with automatic cancellation of stale requests |
| 🎭 **Browse & Vibes** | **22 Curated Modes** | Lazy-loaded cards across 4 groups hydrated via 2-step editorial playlist fetching & 30-min memory cache |
| 🏠 **Personal Home** | **Smart Discovery Shelves** | Taste-blended carousels, Time-of-Day mixes, Discover Weekly, Daily Mixes, Curated Playlists & Artist Radios |
| 📊 **Wrapped & Stats** | **On-Device Analytics** | Personal listening stats, top artists/tracks, play history, and shareable visual song cards |
| 🌙 **Sleep Timer** | **End-of-Track / Countdown** | Fall asleep peacefully with configurable sleep timers |
| 👤 **Multi-Profile** | **Local Accounts** | Guest & local profiles stored safely in Room with per-user likes, playlists, history, and taste weights |
| 🔄 **Factory Reset** | **Full Local Control** | Clear cached data, offline audio, or reset profiles directly inside the app |

---

## 🧠 Multi-API Engine & Reliability

Auralis uses an isolated adapter architecture so different music sources never break each other's parsers or freeze the UI.

```text
                    ┌────────────────────────────────────────┐
                    │         UnifiedSearchRepository        │
                    │  Exact query • Gap-fill • Dedupe       │
                    └──────────────────┬─────────────────────┘
                                       │
           ┌───────────────────────────┼───────────────────────────┐
           ▼                           ▼                           ▼
   ┌───────────────┐           ┌───────────────┐           ┌───────────────┐
   │  MirrorRouter │           │ Audius API    │           │ Jamendo API   │
   │  (Tier 1)     │           │ (Tier 2)      │           │ (Optional)    │
   └───────┬───────┘           └───────┬───────┘           └───────┬───────┘
           │                           │                           │
   saavnx.vercel.app           AudiusMapper               JamendoMapper
   ──(450ms hedge)──▶          (>= 45s full)              (Lo-Fi / Focus)
   saavn.sumit.co
           │
   JioSaavnMapper
           └──────────────┬────────────┘
                          ▼
             Unified `Track` Model
         + Local `SearchRanker` Scoring
                          ▼
            Media3 ExoPlayer Playback
```

### 🛡️ Smart Routing & Performance
| Mechanism | How It Works |
| :--- | :--- |
| **Staggered Hedge Routing** | Queries the healthiest primary host first (`saavnx.vercel.app`), only hedging to backup (`saavn.sumit.co`) after **450ms** or failure |
| **429 Cooldown Manager** | Exponential cooldown on `HTTP 429` (**30s → 2m → 5m** + `Retry-After`) and **60s** cooldown on `5xx`/timeouts; cooling hosts are skipped |
| **Request Coalescing** | Identical in-flight requests share one `Deferred` so concurrent Home shelves never hammer the same endpoint |
| **Concurrency Guard** | Outbound calls are bounded via a `Semaphore(6)` to keep the main thread and emulator responsive |
| **SWR LRU Caching** | In-memory stale-while-revalidate caching (`30m` charts/vibes, `15m` search, `2h` lyrics/artists, `30m` resolved URLs) + 15 MB OkHttp disk cache |
| **Cross-API Gap Fill** | User searches automatically query **Audius** when Tier 1 returns `< 5` songs or top-3 title similarity `< 0.75` |
| **2-Phase Home Launch** | Renders skeletons instantly on frame 0, hydrates cached snapshots, loads Phase A immediately, and staggers Phase B by `250ms` off the main thread |

---

## 🎯 Search Re-Ranker & Category Hydration

### 🔎 Local Search Re-Ranker (`SearchRanker`)
Manual search sends your **exact typed query** (debounced `300ms`, prior requests cancelled) to `/api/search/songs?limit=25` and `/api/search/playlists?limit=10`, then scores songs locally:

| Rule | Score | Condition |
| :--- | :---: | :--- |
| **Prefix Match** | **`+50`** | Song title or artist starts with your query |
| **Recent Release** | **`+20`** | Track release year is `2023` or newer |
| **Older Release** | **`-15`** | Track year is `2018` or older *(skipped if you type a year or `old`, `90s`, `2000s`, `classic`, `retro`)* |
| **Unwanted Edit** | **`-60`** | Title contains `Jukebox`, `Non Stop`, `Ringtone`, `Karaoke`, `8D Audio`, or `Slowed` *(unless you typed it)* |

### 🗂️ 2-Step Browse & Vibes Hydration
Category buttons **never** call `/api/search/songs`. Instead, tapping any card:
1. Calls `GET /api/search/playlists?query={mappedEditorialQuery}&limit=5`
2. Skips playlists containing **`Jukebox`**, **`Non Stop`**, or **`Ringtone`**
3. Fetches actual songs from the top 1–2 playlists via `GET /api/playlists?id={id}&limit=40`
4. Merges, deduplicates by song ID, filters playable full tracks, and caches for **30 minutes**

| Category | Mapped Editorial Playlist Query |
| :--- | :--- |
| 🔥 **Trending Now** | `Trending Today` |
| 🏆 **Top Charts** | `Top 50 India` |
| 🇮🇳 **Hindi** | `Trending Hindi` |
| 🪘 **Punjabi** | `Trending Punjabi` |
| 🌍 **English** | `Top 50 Global` |
| 🏋️ **Gym** | `Workout Hits` |
| 🌙 **Chill / Lo-Fi** | `Hindi Lofi` |
| 🎉 **Party** | `Bollywood Party Hits` |
| 💔 **Sad** | `Best Of Sad Songs Hindi` |
| 📼 **90s / 2000s** | `2000s Bollywood Hits` |

*(Plus Viral Hits, New Releases, Bhojpuri, Haryanvi, Desi Hip-Hop, South Hits, Road Trip, Indie India, Phonk, and Sufi — 22 vibes total!)*

---

## 🛠️ Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language** | Kotlin `2.4.21`, Coroutines & Flow `1.10.2` |
| **UI & Design** | Jetpack Compose (BOM `2024.09.00`), Material Design 3, Material Icons Extended |
| **Architecture** | MVVM (`ViewModel` + `StateFlow` + `collectAsStateWithLifecycle`) |
| **Audio & Media** | AndroidX Media3 `1.5.1` (`exoplayer`, `session`, `datasource-okhttp`, `database`) |
| **Networking** | OkHttp `4.10.0`, `kotlinx-serialization-json` `1.7.3` |
| **Images** | Coil Compose `2.7.0` |
| **Persistence** | Room `2.7.0` (with KSP `2.3.14`), DataStore Preferences `1.1.7` |
| **Build & CI** | Gradle `9.3.1` (Kotlin DSL), AGP `9.1.1`, JDK `21`, GitHub Actions |

---

## 📁 Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Adaptive app shell, bottom nav & back handling
├── data/                                # Room database, DAOs, entities & repository
├── model/                               # Core data models & 22 BrowseVibeSpecs
├── network/
│   ├── MirrorRouter.kt                  # Staggered hedging, 429 cooldowns & coalescing
│   ├── MusicApiClient.kt                # Multi-source client, playlist hydration & LRCLIB
│   ├── SearchRanker.kt                  # Exact local search scoring & title normalization
│   ├── SwrLruCache.kt                   # Bounded SWR LRU cache with TTL tiers
│   ├── UnifiedSearchRepository.kt       # Cross-API aggregation & deduplication
│   └── adapters/                        # Track, JioSaavnMapper, AudiusMapper, JamendoMapper
├── player/
│   ├── AudioCacheSingleton.kt           # Shared Media3 SimpleCache
│   ├── AudioEffectsEngine.kt            # Equalizer & audio effects
│   ├── PulseBeatPlaybackService.kt      # Background MediaSessionService
│   └── PulseBeatPlayerManager.kt        # ExoPlayer queue & silent duration guard
├── recommendation/                      # Taste blending, cooldowns & shelf planners
├── share/                               # Shareable song card rendering & export
├── ui/
│   ├── components/                      # Top bar, banners, toast pills & reusable UI
│   ├── screens/
│   │   ├── HomeScreen.kt                # Fast parallel Home discovery shelves
│   │   ├── SearchScreen.kt              # Debounced search & 22 grouped Vibe cards
│   │   ├── MiniPlayerAndNowPlaying.kt   # Player + floating synced lyrics overlay
│   │   ├── LibraryAndDetailScreens.kt   # Library, liked songs, playlists, albums & artists
│   │   ├── WrappedAndLocalScreens.kt    # Listening stats & local audio browser
│   │   ├── TastePickerSheet.kt          # Language & mood taste customization
│   │   ├── PulseBeatSheetsAndDialogs.kt # Sheets, dialogs, settings & feedback
│   │   └── MasterAdminScreen.kt         # Diagnostic dashboard
│   └── theme/                           # Material 3 colors, typography & shapes
└── viewmodel/                           # PulseBeatViewModel state & orchestration
```

---

## 📲 Download & Install (APK)

### Option 1: Direct 1-Click APK Download *(Recommended — No Login, No Unzip)*
1. Tap the permanent link on your Android phone:
   **[`Auralis.apk` (Always Latest)](https://github.com/Divyanshverse/Auralis--for-Android-/releases/latest/download/Auralis.apk)**
2. Open the downloaded **`Auralis.apk`** and tap **Install** *(or **Update** — your likes, playlists, and downloads stay intact!)*.
3. If prompted, allow *"Install unknown apps"* for your browser.

### Option 2: Build Locally
```bash
# 1. Clone the repository
git clone https://github.com/Divyanshverse/Auralis--for-Android-.git
cd Auralis--for-Android-

# 2. Decode the debug keystore (first time only)
tr -d '\r\n ' < debug.keystore.base64 | base64 -d > debug.keystore

# 3. Build the debug APK (requires JDK 21 & Android SDK)
chmod +x gradlew
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## 🤖 Continuous Integration

Every push to `main` / `master` (or manual dispatch) runs `.github/workflows/build-apk.yml`:

| Step | Action |
| :--- | :--- |
| 📥 Checkout | `actions/checkout@v7` |
| ☕ JDK 21 | `actions/setup-java@v6` (Temurin) |
| 🤖 Android SDK | Native `ANDROID_HOME` setup & automatic license acceptance |
| 🐘 Gradle Cache | `gradle/actions/setup-gradle@v6` |
| 🔐 Signing | Decodes `debug.keystore.base64` (with `keytool` fallback) |
| 📦 Build & Release | `:app:assembleDebug` → published directly as **`Auralis.apk`** on the rolling `latest` Release (plus backup artifact) |

---

## 🔒 Privacy

- **Zero Ads & Zero Trackers:** No advertising SDKs or behavioral analytics.
- **Local-First Storage:** Likes, custom playlists, listening stats, search history, and downloaded tracks stay on your device via Room & DataStore.
- **Minimal Permissions:** Uses only what playback, notifications, networking, and optional local audio playback require.

---

## 🙏 Acknowledgements

- **[Media3 / ExoPlayer](https://developer.android.com/media/media3)** for reliable Android audio playback
- **[LRCLIB](https://lrclib.net)** for open, time-synced lyrics
- **[Audius](https://audius.co)** for open full-length music streaming fallback
- **[Jetpack Compose](https://developer.android.com/compose)** & **Material 3** for the UI foundation

---

<div align="center">

Made with ❤️ by [**Divyanshverse**](https://github.com/Divyanshverse)

*Star ⭐ this repository if you enjoy Auralis!*

</div>
