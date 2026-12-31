# Icon "Theme colors" (follows wallpaper / light-dark) and a new launch animation (LaunchSplash; not built yet)

# Release: one update channel per ABI (UpdateChannel, tools/channel_release.py, release.yml; not run yet)

# Media3 1.10.1 -> 1.11.2 (not built or run; to undo: SharedModules/constants.gradle and SabrMediaSource DummyTrackOutput)

# Lock screen, error log, scroll (not built or run yet)

- New LockScreenOverlay: player over the lock screen in audio-only mode (Settings > Audio).
- New ErrorLog: crashes and playback errors, Settings > Advanced > Error log.
- GlassScrollGate also pauses blur on fast finger drags; AmbientGlow skips frame reads while scrolling.

# MeeTube changes (copy each file over the original at the same path)

1. mobile/src/stmobile/java/com/newtube/mobile/ui/browse/HomeRowsAdapter.java
   - setRecycleChildrenOnDetach(true) on Home shelves: smoother scroll, fewer card views in memory.

2. mobile/src/stmobile/java/com/newtube/mobile/ui/browse/VideoCardAdapter.java
   - The info line under a card title follows the title's direction (Arabic title -> right-aligned line).

3. mobile/src/stmobile/java/com/newtube/mobile/ui/playback/MobilePlaybackActivity.java
   - Fullscreen button tucks away while scrolling down the watch page, returns scrolling up / at top.
   - COMPACT_DOT is now the same bullet as the other meta separators.

4. mobile/src/stmobile/res/layout/include_watch_details_compact.xml
   - 8dp spacing around the dots in the channel / subscribers / views line (was 6dp).

5. mobile/src/stmobile/java/com/newtube/mobile/player/Media3SubtitleManager.java
   - Auto-caption dedup only cuts a repeated line START (no longer deletes words elsewhere).
   - Caption buffer reset on media item change and on seek.
   - Mostly-Arabic caption lines get a right-to-left mark so they lay out right-to-left.

6. mobile/src/test/java/com/newtube/mobile/player/Media3SubtitleManagerRtlTest.java
   - New unit test for the Arabic/RTL line detection.

Not built or run: no Android SDK or network was available. Build and test before release.
Arabic numbers/dates: Settings > General > Language (YouTube sends them in that language).
