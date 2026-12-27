# Dotly 0.7 device checks

Use the root `app` project on `dotly-touch-icon`. The Claude subproject is a different app.

## Automated checks

Run `sh checks/run.sh` with JDK 17+ for the geometry, expiry and priority checks. This covers 320–840 dp screen widths and independent density values, left, centre and right lenses, wide notches, and floating placement. These are coordinate calculations.

The **Dotly device checks** workflow builds both the app and instrumentation APK, runs on a fresh Android 14 emulator, and uploads its UI screenshots, results, and any available screen recording to **island-screens**. The test package publishes an Android media session with generated covers and timed text fixtures. It never plays audio or contacts lyric providers. The fixtures are absent from the app APK.

Use `checks/device.sh` only with a dedicated disposable emulator. It installs both debug APKs, grants notification and overlay access on the emulator, changes the virtual screen size, and records its screen. It is unsuitable for a personal phone.

## On a physical phone

1. In **Live**, grant display over other apps, start the island, and connect notification access. **Settings** distinguishes Android permission from listener connection. If the listener is disconnected, tap **Reconnect listener**.
2. In **Settings**, tap **Send test notification**. Grant posting permission for this test if asked. Check for receipt, tap the incoming banner, and dismiss outside.
3. Play a track in WAVR. On the phone launcher check cover, camera gap and bars. Tap the lower edge to expand. Verify pause, resume, skips, seeking and queue selection for actions the app supplies. Change track and verify the cover updates.
4. Open **Lyrics** in the island. Verify active text stays in sync before and after seeking. In **Player**, try a local LRC or TTML file, then tap a line to seek. Turn off **Online lyrics** in **Settings** and verify that imported lyrics still work.
5. Receive two real messages while music plays. Check the banner, action buttons and activity strip. Dismiss one notification in Android and verify the other remains. Switch **Notifications** off and verify alerts disappear. Test per-app filtering and message privacy.
6. Test **Fit** on centre, left and right punch holes. Compare the real lens with the gap. A screen recording omits the physical lens. Choose **Float below status bar** if Android takes the taps. Check portrait, landscape, large text and reset.
7. Try the five-minute timer alongside music. Tap the second bubble, use pause, resume and reset. Check stopwatch laps and timer expiry. Test torch on hardware with a flash. Test Focus with and without policy access, Hotspot settings, calendar and weather with and without permissions.
8. Revoke notification access, restore it, lock the phone and check privacy. Stop Dotly in **Settings** and verify the overlay disappears.

## Scope

The system controls the status bar. A media app can withhold its queue, rating, artwork or seeking. The animated bars represent playing and paused states. Sports details and notification actions come from the source notification. Actions requiring text input stay in the source app. Local lyrics stay in memory for the current track. Online matching sends track metadata to [lrc.red](https://lrc.red/api) and LRCLIB when enabled.
