# PodBox

A free, open-source Android podcast player with **time-synced subtitles**. No accounts, no
subscriptions, no ads — the whole app is MIT licensed.

The subtitle feature works offline-first: if a podcast publishes a transcript in its RSS feed
(Podcasting 2.0 `<podcast:transcript>`), PodBox reads it for free. If it does not, you can point
PodBox at a transcribe endpoint you host yourself (a Cloudflare Worker is included).

## What is in the app

- **Home** — today's date, continue listening, your podcasts, new episodes with filters.
- **Discover** — genre shelves pulled from Apple's public podcast directory (no key).
- **Search** — podcast search, follow/unfollow.
- **Library** — queue, favourites, subscriptions, recently played.
- **Now Playing** — artwork, a real seek bar, ±10/30s, speed, sleep timer, and a bottom sheet
  with **Transcript**, **Queue** and **Show notes**.
- **Profile & Settings** — tap the avatar in the top bar to edit your name, captions,
  transcripts, storage and accent colour.
- **Transcript** — time-synced to the playhead: the current paragraph is highlighted and the list
  scrolls with the audio. Tap any line to jump there.
- **CC overlay** — the spoken line is drawn over the artwork while captions are enabled.
- **Onboarding** — a local profile (name + interests) stored only on the device.

## How the subtitles stay in sync

1. The episode's RSS item is parsed for `<podcast:transcript url="…" type="text/vtt">`.
2. VTT, SRT and Podcasting 2.0 JSON transcripts are parsed into `Cue(startMs, endMs, text)`.
3. A 150 ms ticker reads the Media3 player position; the transcript looks up the active cue by
   binary search and highlights / auto-scrolls to it. Tapping a line seeks the player.

## Transcription: the free routes

PodBox tries these in order, so most episodes cost nothing and need no setup:

1. **The podcast's own transcript.** Many feeds publish `<podcast:transcript>` (VTT/SRT/JSON).
   PodBox reads it directly — instant, offline, zero cost.
2. **On-device Whisper (primary).** A 75 MB `ggml-tiny.en` model is bundled in the APK and runs
   entirely on the phone via whisper.cpp (no key, no server, works offline). Audio is decoded to
   16 kHz mono with MediaCodec and transcribed in 5-minute blocks so captions appear as they are
   ready. Generated captions are cached on disk, so an episode is only transcribed once.
   Settings → *Subtitles & transcript* → **On-device captions** turns it off.
3. **A free Whisper key.** Settings → *Free Whisper key (Groq)*. Keys are free at
   console.groq.com (no card). PodBox downloads the audio, uploads it, and gets a
   time-stamped VTT back — usually within a few seconds. Used when on-device captions are off or
   fail.
4. **Your own transcribe worker.** Self-hosted (Cloudflare Workers AI), see below.

If an episode has none of these, the transcript panel tells you exactly which step to take.

## Running the transcribe worker (optional)

Only needed for episodes with no published transcript.

```bash
cd server
npm install -g wrangler
wrangler login
wrangler deploy   # server/wrangler.toml already sets the AI binding and vars
```

Then in PodBox → Settings → *Transcribe endpoint*, paste `https://<your-worker>.workers.dev`.

The worker exposes `GET /health` and `GET /transcribe?url=<audio>&format=vtt|srt|json|text`
(plus `POST /transcribe` with a JSON body). Results are cached for an hour, audio is capped at
25 MB, and private/local hosts are blocked. Workers AI has a free daily allowance; a very long
episode may exceed a single request limit (the worker returns 413 in that case).

## Build

The APK is built by GitHub Actions on every push to `main`:

- **Actions → Android CI → latest run → Artifacts → `podbox-debug` / `podbox-release`**

Locally (needs JDK 17, an Android SDK with platform 36, NDK 27.0.12077973 and CMake 3.22.1 —
the Whisper engine is built from `app/src/main/cpp`):

```bash
gradle :app:assembleDebug
```

Package: `com.dwip.podbox` · minSdk 26 · targetSdk 36

## Stack

Kotlin, Jetpack Compose (Material 3), Media3 ExoPlayer + MediaSessionService for background
playback and notifications, Coil for artwork. No DI framework, no network library, no database —
the whole data flow lives in `AppState.kt` and `data/Store.kt`.

## Credits

- Motion: [Rive](https://rive.app) (`.riv` files) and [Lottie](https://airbnb.io/lottie/) (`.json` loaders).
  The bundled `res/raw/*.riv` files are MIT-licensed samples from
  [rive-app/rive-android](https://github.com/rive-app/rive-android) standing in until PodBox's own
  art lands.
- Interaction references: [60fps.design](https://60fps.design) (splash, mascot, loading, pulse,
  stagger, spring physics, success state, confetti, ticker, shared element).
- Layout references: [refero.design](https://refero.design).
- Podcast search and artwork: Apple's public iTunes Search API.

## Licence

MIT — see [LICENSE](LICENSE).
