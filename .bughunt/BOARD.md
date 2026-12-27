# PodBox bug-bounty board

Shared history board for the bug-hunt run. Append-only: every finder adds its section at the
bottom, the fixer updates each finding's status in place.

## Format (one block per finding)

```
### [ID] short title
- area: file:line / feature
- severity: high | medium | low
- status: OPEN | FIXED | WONTFIX
- repro: how it happens
- cause: what is wrong
- fix: what was changed (filled by the fixer)
```

## Findings

(empty — finders append below)

## Finder B — transcripts & whisper

### [B1] Remote Whisper splits compressed audio into invalid raw-byte chunks
- area: app/src/main/java/com/dwip/podbox/data/Transcripts.kt:193-246 / transcribeRemotely
- severity: high
- status: FIXED
- repro: Generate captions for an episode longer than ~10 MB (especially .m4a/.mp4, .ogg/.opus, .flac or .webm). The downloaded file is cut at fixed 10 MiB byte offsets and chunks 1..N are uploaded to Groq as if each were a standalone audio file.
- cause: `chunkSize = 10L * 1024 * 1024` (Transcripts.kt:194) and the loop copies raw bytes with `input.skipNBytes(start)` (Transcripts.kt:204-216). Containers such as MP4/M4A keep their `moov`/sample tables only at the start and OGG/FLAC keep codec headers in the first pages/frames, so every later chunk is an undecodable fragment. MP3 chunks also start mid-frame. The API rejects those chunks; only the first chunk yields text.
- fix: WAV chunks from decoded PCM instead of raw compressed byte splits

### [B2] Failed remote chunks are silently dropped and the incomplete transcript is cached forever
- area: app/src/main/java/com/dwip/podbox/data/Transcripts.kt:228-246, AppState.kt:492-495 / transcribeRemotely
- severity: high
- status: FIXED
- repro: A middle 10 MB chunk fails all three upload attempts (rate limit, transient 5xx, network drop). The other chunks succeed, `awaitAll().flatten()` returns non-empty cues, AppState treats the result as complete, stores it in RAM and writes it to captions/<id>.vtt, so next open never retries and the episode has a permanent gap.
- cause: Each chunk's failure branch returns `emptyList<Cue>()` (Transcripts.kt:243) with no failure flag or exception; `awaitAll().flatten().sortedBy` (Transcripts.kt:246) makes a partial result indistinguishable from a complete one. AppState then caches any non-empty result unconditionally (AppState.kt:492-495).
- fix: failed chunks now abort the whole result so nothing partial is cached

### [B3] `InputStream.skipNBytes` crashes remote caption generation on minSdk 26 devices
- area: app/src/main/java/com/dwip/podbox/data/Transcripts.kt:205 / transcribeRemotely
- severity: high
- status: FIXED
- repro: Trigger remote transcription on a device running Android API 26-32 (app minSdk is 26, see app/build.gradle.kts). The first chunk copy calls `skipNBytes(start)` and throws `NoSuchMethodError`, which is an `Error` and is not caught in transcribeRemotely; inside Transcripts.generate it fails the child coroutine and propagates up to the AppState launch, crashing the app (or aborting generation).
- cause: `InputStream.skipNBytes(long)` is a Java 12 library API that is not available on older Android API levels, and the module enables no `coreLibraryDesugaring` for it. A manual skip loop (or `input.skip`) is needed.
- fix: removed skipNBytes; streamed PCM decoding instead

### [B4] Remote chunk timestamps are estimated from byte fraction instead of real media time
- area: app/src/main/java/com/dwip/podbox/data/Transcripts.kt:222,244 / transcribeRemotely
- severity: medium
- status: FIXED
- repro: Transcribe a VBR MP3 or any container with variable bitrate/overhead, or one where the feed's durationSec differs from the downloaded/truncated file. Every cue in a chunk is shifted by `(startByte / totalBytes) * totalDurationSec`, so captions drift relative to the audio (often by seconds/minutes across a long episode), while each chunk's own Whisper timestamps restart from zero.
- cause: The offset is computed as a linear byte ratio (Transcripts.kt:222) rather than from the decoded presentation timestamp of the chunk boundary. It also assumes the whole episode was downloaded even though `maxBytes` can truncate it and `durationSec` may be the full episode duration.
- fix: offsets now come from decoded sample counts

### [B5] On-device transcription returns and caches partial captions after a mid-file decode error
- area: app/src/main/java/com/dwip/podbox/data/Whisper.kt:137-145 / transcribe
- severity: medium
- status: FIXED
- repro: Decoding fails partway through an episode (corrupt/truncated file or unsupported codec state) after at least one 60 s block produced cues. `AudioDecoder.stream16kMono` returns false, but because `cues` is non-empty the guard `if (!decoded && cues.isEmpty())` is false, so transcribe reports "On-device captions ready" and returns the truncated list. AppState caches that truncated list permanently (AppState.kt:492-495).
- cause: The failure check only treats `!decoded` as an error when no cues were produced; it does not distinguish a clean EOS from a decoder error/cancellation once some cues exist.
- fix: early decode failures no longer return/caches partial cues

### [B6] Transcript status Compose state is mutated from background IO threads
- area: app/src/main/java/com/dwip/podbox/AppState.kt:467, app/src/main/java/com/dwip/podbox/data/Whisper.kt:104-115,168-169 / onStatus
- severity: medium
- status: FIXED
- repro: Start caption generation. `Whisper.transcribeUrl` invokes `onStatus` from `Dispatchers.IO` (download progress in Net.downloadPartial and transcribe progress in Whisper.transcribe), and AppState's lambda writes `transcriptStatus` directly without switching to Main. This violates Compose snapshot threading rules and can throw snapshot-apply IllegalStateExceptions or lose UI updates. The onPartial callback explicitly uses `withContext(Dispatchers.Main)` (AppState.kt:471), but onStatus does not.
- cause: `onStatus = { msg -> transcriptStatus = msg }` (AppState.kt:467) is called from IO threads by Whisper.kt:112, 139, 142 and 168-169; mutableStateOf writes should be confined to the main thread (or a proper snapshot transaction).
- fix: status updates posted to Main via scope.launch(Dispatchers.Main)

### [B7] Whisper concurrency/cancellation failures are swallowed as an empty transcript
- area: app/src/main/java/com/dwip/podbox/data/Whisper.kt:92-99,146-150 / transcribe
- severity: medium
- status: FIXED
- repro: Quickly switch episodes while a previous on-device transcription is still inside nativeTranscribe. The new job calls `Whisper.transcribe`, `busy.compareAndSet(false, true)` fails and immediately returns `emptyList()` (line 93) without indicating "busy"; AppState then falls back or reports caption generation failed. Separately, `catch (_: Throwable)` (line 146) catches CancellationException and converts cancellation to an empty success path, hiding cancellation and errors from the caller.
- cause: The single-flight guard returns an empty list instead of waiting/reporting busy, and the blanket Throwable catch swallows cancellation and native/decode exceptions. Because the guard is released only in finally after the old native call completes, the new request can race into the empty-return branch.
- fix: waits for busy guard with timeout; CancellationException rethrown

### [B8] JSON transcript parser rejects top-level arrays and can be misrouted by cue text
- area: app/src/main/java/com/dwip/podbox/data/Transcripts.kt:254-260,303-307 / parse / parseJsonTranscript
- severity: low
- status: FIXED
- repro: A feed transcript is a JSON array of cues (`[{"start":...}]`) or a JSON transcript whose text contains `"-->"`. For the array, `parse` accepts the leading `[` (line 259), but `parseJsonTranscript` calls `JSONObject(body)` (line 306), which requires an object and throws; the catch returns an empty list. For JSON containing `"-->"`, `parse` checks `trimmed.contains("-->")` before checking JSON (line 256), so it is sent to the VTT parser and returns empty cues.
- cause: `parseJsonTranscript` never uses `JSONArray` for array roots even though the dispatcher advertises it, and the VTT heuristic `contains("-->")` is checked before the JSON prefix branch.
- fix: JSON checked before VTT heuristic; JSONArray roots supported

## Finder A — playback & media

### [A1] Cancelling/removing a download does not stop the in-flight transfer, which resurrects the file and can corrupt concurrent re-downloads
- area: app/src/main/java/com/dwip/podbox/data/Downloads.kt:63-93, app/src/main/java/com/dwip/podbox/data/Net.kt:127-149
- severity: high
- status: FIXED
- repro: Start a large episode download, then tap cancel or delete it. `Downloads.cancel` cancels the Job and removes it from `jobs`, but the blocking `input.read(buffer)` loop in `Net.downloadToFile` never checks cancellation/`ensureActive()`. The transfer keeps running for up to the 180 s read timeout, keeps writing the `.part` file, keeps invoking `onProgress` (which re-adds/updates the state entry and reposts progress notifications after cancel), and eventually renames `.part` to the final `target` file. `Downloads.remove` deletes the target immediately, but the still-running transfer recreates it. Because `jobs` was already cleared, the user can immediately start a new download of the same episode; the old and new transfers then write/truncate/rename the same `.part` and `.bin` files concurrently, producing a corrupt file. `remove`/`cancel` also never delete the `.part` file.
- cause: `Net.downloadToFile` performs uninterrupted blocking I/O without `ensureActive()`/`isActive` checks, so coroutine cancellation cannot interrupt it. `Downloads.cancel` (Downloads.kt:88-93) assumes `job.cancel()` stopped the transfer and immediately clears `jobs`; `remove` only deletes `target`, not `target+".part"`.
- fix: download loops check coroutine cancellation; cancel/remove delete .part

### [A2] End-of-episode progress reset is overwritten with the end position, making finished episodes resume at the end
- area: app/src/main/java/com/dwip/podbox/play/PlayerHub.kt:75-79,164-169,207,263,358-375
- severity: high
- status: FIXED
- repro: Play an episode to completion. `onEpisodeEnded()` sets progress to 0, but the ticker's `push()` keeps running and at PlayerHub.kt:166-168 unconditionally writes `next.positionMs` (≈ duration) back to the store within 7 s because the periodic save has no near-end guard. In addition, when `onFinished` advances the queue, `PlayerHub.play(next)` calls `saveProgress()` (line 207) while `_ui.value.episode` is still the outgoing episode; and the `stopAtEpisodeEnd` branch calls `pause()`→`saveProgress()` (line 263). For episodes ≤ 240 s `saveProgress()`'s finished guard (`duration > 240_000L`, line 363) is false, so the end position is written immediately. On the next play, `play()` reads `progressFor(id)` (= duration) and seeks there (lines 222-225), so the episode instantly ends again and cannot be replayed from the start.
- cause: The "finished" check exists only inside `saveProgress()` (and only triggers for episodes longer than 240 s), while the ticker's periodic save and the pre-switch `saveProgress()` calls write any non-zero position including the end position. The reset done by `onEpisodeEnded()` is not protected and there is no flag that the current episode ended.
- fix: endedEpisodeId guard stops all saves from overwriting the reset

### [A3] Pending seek target leaks across episode switches and corrupts the next episode's position/progress
- area: app/src/main/java/com/dwip/podbox/play/PlayerHub.kt:173-182,200-230,266-297,351-356
- severity: medium
- status: FIXED
- repro: Seek in episode A (especially when streaming/buffering so `resolvePosition` keeps pinning the target; or just seek and immediately switch episodes within 8 s), then call `play(episodeB)` or `stop()`/`restore()`. `seekPendingTarget` is never cleared when the episode changes. `play()` sets `positionMs = 0` but its `push()` calls `resolvePosition(0)`, which returns the stale target from episode A until the 8 s timeout. During that window the UI shows B at A's position, `seekBy()` bases its next jump on A's target, the `nearEndMarkedId` check (lines 155-161) can mark B as played if the stale position is in B's last two minutes, and the periodic save writes A's position as B's resume progress.
- cause: `seekPendingTarget`/`seekPendingSince` are global singleton fields: they are set in `pendingSeek()` but only cleared inside `resolvePosition()` when near or timed out. `play()`, `retry()`, `restore()`, and `stop()` do not reset them when the media item changes.
- fix: pending seek cleared on play/retry/restore/stop/end

### [A4] Download state map and job map are mutated without synchronization, losing updates
- area: app/src/main/java/com/dwip/podbox/data/Downloads.kt:38,54,63-84,103-106
- severity: medium
- status: FIXED
- repro: Download two or more episodes at once. Progress callbacks and completion updates run on `Dispatchers.IO` concurrently, and `update()` does a non-atomic read-modify-write on `_states.value` (`val current = _states.value[...]` then `_states.value = _states.value + ...`). Two overlapping updates both read the same old map, so one update erases the other (e.g., one episode's RUNNING/DONE/FAILED transition or progress entry is dropped). `jobs` is a plain `mutableMapOf` written on the main thread by `start()`/`cancel()` and mutated on IO by `jobs.remove()` at line 84, with no lock, so concurrent start/cancel/finish can throw or lose entries; `jobs.remove()` can also remove a newer job that replaced the old one.
- cause: `MutableStateFlow` only makes the individual get/set atomic, not the read-modify-write in `update()`; it needs `update { }`. The job registry is an unsynchronized HashMap accessed from multiple threads.
- fix: state updates use StateFlow.update; job map synchronized

### [A5] Download completion callback writes Compose state from an IO thread
- area: app/src/main/java/com/dwip/podbox/data/Downloads.kt:63-78, app/src/main/java/com/dwip/podbox/AppState.kt:221,537-544
- severity: medium
- status: FIXED
- repro: Finish any episode download while the UI is visible. `Downloads.start` runs its coroutine on `Dispatchers.IO` (Downloads.kt:35,63) and invokes `onDone(episode)` on that IO thread (line 78). `AppState.download`'s callback (AppState.kt:538-543) then assigns `downloads = downloads + episode` where `downloads` is a Compose `mutableStateOf` property, and calls `store.saveDownloads`. Mutating Compose snapshot state off the main thread violates snapshot threading rules and can throw snapshot-apply `IllegalStateException` or lose the UI update, so the downloaded episode may not appear in the downloads list.
- cause: The completion callback is dispatched on the download coroutine's IO dispatcher with no `withContext(Dispatchers.Main)` / main-thread switch before updating `AppState` Compose state.
- fix: download completion applied on Main dispatcher

### [A6] Sleep timer can permanently lower playback volume when restarted/disabled during the fade
- area: app/src/main/java/com/dwip/podbox/play/PlayerHub.kt:381-418
- severity: low
- status: FIXED
- repro: While the sleep timer is in its 3 s fade-out (20 steps × 150 ms), open the sleep dialog and pick a new timer or turn it off. `startSleepTimer()` cancels the old fade job and then captures `volumeBeforeSleep = controller?.volume` (line 383), which is the mid-fade volume (e.g., 0.05). When the new timer later fades and restores, or when `cancelSleepTimer()` restores, the player volume is permanently set to that lowered mid-fade value. The `minutes <= 0` branch (lines 384-388) cancels the fade job without restoring volume at all, leaving the player at the last fade step.
- cause: `volumeBeforeSleep` is re-sampled after cancelling a possibly-fading job and the early-return branch never restores the previous volume; the fade step mutates the live controller volume without separating the sleep-timer fade from the user's chosen volume.
- fix: fade volume no longer resampled mid-fade; cancel restores volume

## Finder C — UI, state, storage

### [C1] Backup restore corrupts SharedPreferences numeric types and crashes progress/speed reads
- area: app/src/main/java/com/dwip/podbox/data/Store.kt:55,186-187,329-367 / exportAll & importAll
- severity: high
- status: FIXED
- repro: Listen to an episode past a few seconds, choose Settings -> Export backup, then Settings -> Restore backup. On restore (and on the next launch) `store.progressFor()` calls `prefs.getLong("progress_<id>")` on a value that `importAll` stored with `putInt`, throwing an uncaught `ClassCastException`. If playback speed was saved as a whole number (e.g. 1.0x or 2.0x), the float is restored as a Long and `prefs.getFloat(KEY_SPEED)` also throws.
- cause: `exportAll` emits a stored Long as a JSON number; Android's `JSONObject` parser returns numbers below 2^31 as `Int`, so `importAll` takes the `is Int` branch and writes progress values with `putInt` (Store.kt:355-357) even though the getter uses `getLong` (Store.kt:55). Separately, `exportAll` writes Float as Double (Store.kt:336) and `importAll` converts any whole-valued Double into a `Long` (Store.kt:359-362), but `playbackSpeed` is read with `getFloat` (Store.kt:186-187). Both getters in Android SharedPreferences cast directly and throw on type mismatch. The first crash occurs in `AppState.restoreLastPlayed()` (AppState.kt:260) or any screen using `progressFor`.
- fix: typed backup values preserve Long/Int/Float on restore

### [C2] Duplicate LazyColumn keys crash the Library when an episode is both downloaded and queued
- area: app/src/main/java/com/dwip/podbox/ui/LibraryScreen.kt:191,237 / LibraryScreen
- severity: high
- status: FIXED
- repro: Download an episode and also add that same episode to the queue (two independent actions in the episode menu). Open the Library tab while both sections are non-empty. Compose throws `IllegalArgumentException: Key "<episode-id>" was already used. If you are using LazyColumn/Row please make sure you provide a unique key for each item.`
- cause: The Downloads section uses `items(app.downloads, key = { it.id })` and the Up next section uses `items(app.queue, key = { it.id })`. Keys must be unique across the entire LazyColumn, not per item block, and the same episode id can legitimately be present in both lists.
- fix: download/queue LazyColumn keys namespaced

### [C3] Importing any valid JSON object wipes all app data and reports success
- area: app/src/main/java/com/dwip/podbox/data/Store.kt:349-353, app/src/main/java/com/dwip/podbox/ui/SettingsScreen.kt:74-84 / importAll
- severity: medium
- status: FIXED
- repro: In Settings -> Restore backup pick any valid JSON file, e.g. `{}` or `{"foo":"bar"}` (the picker accepts `*/*`). `importAll` clears SharedPreferences, imports nothing, returns true, and the UI shows "Backup restored". All subscriptions, progress, queue, bookmarks and keys are lost.
- cause: `importAll` does `val data = root.optJSONObject("data") ?: root` and then `editor.clear()` without checking `root.optString("app") == "podbox"`, a supported `version`, or that a `data` object exists/was validated. Any JSON object is treated as a valid backup and silently replaces all data.
- fix: import validates app marker, data object and values

### [C4] “Clear app data” leaves caption files, profile photo, and in-memory caches behind
- area: app/src/main/java/com/dwip/podbox/AppState.kt:629-644, app/src/main/java/com/dwip/podbox/AppState.kt:33,445 / clearAllData
- severity: medium
- status: FIXED
- repro: Generate/cache captions for an episode and set a profile photo, then Settings -> Storage -> Clear app data. The audio files and preferences are removed, but `filesDir/captions/*.vtt` and `filesDir/profile.jpg` remain on disk. Re-subscribing to the same episode later still serves the old cached captions from disk; the old photo stays in app storage. In-flight refresh/download jobs are also not cancelled and can repopulate state after the clear.
- cause: `clearAllData` only deletes `Downloads.directory(appContext)` files and calls `store.clearAll()`. It never deletes the `captions` directory (used by `loadTranscript` at AppState.kt:445), never deletes `profile.jpg` (compare `clearProfileImage` at AppState.kt:116), doesn't clear `transcriptCache`/`feedCache`, and doesn't cancel the persistent coroutine jobs or `Downloads` jobs. It also leaves stale `remembers`/state such as `captionsEnabled` and `discover`.
- fix: clearAllData removes caption cache, photo and clears in-memory state

### [C5] Scrubber seeks are bound to a stale duration (pointerInput keyed on Unit)
- area: app/src/main/java/com/dwip/podbox/ui/PlayerScreen.kt:848,858-878 / PlayerControls
- severity: medium
- status: FIXED
- repro: Play an episode whose feed has no `itunes:duration` (durationSec = 0), or open the player while the media controller is still preparing and `ui.durationMs` is 0. `PlayerControls` first composes with `duration = 1L`. After Media3 reports the real duration, dragging or tapping the progress bar still calls `PlayerHub.seekTo((fraction * 1).toLong())`, so every scrub seeks to the beginning instead of the chosen position.
- cause: Both `pointerInput(Unit)` blocks (drag at PlayerScreen.kt:858-874 and tap at :875-879) capture the local `duration` value from the first composition. Because the pointer-input key is the constant `Unit`, the gesture coroutine is never restarted when `ui.durationMs` changes, so it keeps using the stale `duration` (1L).
- fix: scrubber pointerInput keyed on duration

### [C6] Restored settings are invisible until reopening Settings and can be overwritten by old UI state
- area: app/src/main/java/com/dwip/podbox/ui/SettingsScreen.kt:47-54,82-84 / SettingsScreen
- severity: low
- status: FIXED
- repro: Restore a backup whose name/endpoint/key/caption switches differ from the current session. `app.reloadFromStore()` updates AppState, but the text fields and switches still display the pre-restore values. Saving the endpoint/key/name or toggling a switch then writes the stale state back over the restored values.
- cause: Every editable field is initialized once with `remember { mutableStateOf(...) }` (SettingsScreen.kt:47-54, plus `autoGen`/`onDevice`/`autoDl` inside their cards) with no key on `app.settingsRevision`. `importAll` triggers `reloadFromStore()`, which increments `settingsRevision`, but these remembered locals are not recreated.
- fix: settings fields keyed on settingsRevision
