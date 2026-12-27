# Dotly 0.6 device checks

Use the **Build Dotly test APK** workflow on `dotly-touch-icon`. The separate Claude project builds a different app. Run `sh checks/run.sh` with JDK 17+ for the geometry, expiry and priority checks.

## Reproduce the recorded WAVR session

1. Open Home, allow **Display over apps** and **Notification access**, and start the island. Check for **Connected to Android**. If Android has allowed the listener but disconnected it, use **Reconnect listener**.
2. Press **Send test notification**. Grant posting permission for this one test if asked. Expect the listener receipt in Home. Tap the small pill's lower half. The expanded card should show the test text. Dismiss outside and wait for expiry.
3. Start recording, play WAVR and go Home on the phone. The red system recorder chip should remain separate. Look for album art and moving bars. Pause, resume, switch tracks and confirm the artwork updates.
4. Send a real message to the phone. The app icon should briefly take priority then return to the music. Expand while the alert is active and switch sources at the bottom. Dismiss one of two notifications from the same app and verify the other is unaffected.
5. Test the queue and seek bar with a player that advertises those actions. In Player, try a timed file, then seek by tapping a line. Local lyrics apply only to the current session and track. Check pause, next track and no-match states.
6. Revoke notification access and return to Dotly. Home should show limited access. Restore the permission and verify music returns. Lock the phone and check that no message text is visible.
7. Check **Fit** on centre, left and right punch holes. Adjust placement while looking at the real camera. A screen recording omits the physical lens. Use **Float below status bar** if system touch handling wins. Rotate, return to portrait and reset to auto.
8. Start the timer while music plays. Check the secondary activity and compact swipe. Pause and reset. Stop the service and confirm the overlay disappears.

## Limits to test on real devices

Status-bar icons and touch priority belong to Android. A player can withhold its queue, ratings, artwork or seeking. Sports cards display what the source notification supplies, not an independently fetched scoreboard. The notification action list omits remote-input buttons. Imported lyrics stay in memory. Online matching sends track information to lrc.red and LRCLIB when enabled. Dotly hides the overlay in its own dashboard except for Fit and temporary tests.
