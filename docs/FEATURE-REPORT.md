# Dotly 0.7 design audit

The root Android app is the test build. The original playback, notification and activity services remain the sources of live data.

| Evidence | Change |
| --- | --- |
| Skerry, 1m49s–2m10s. A glanceable score opens into a focused view. | The primary activity owns the island. Score and detail views use only what the notification supplies. |
| Skerry, 2m23s–2m43s. The cover, controls and artwork queue form one surface. | The expanded island and Live share the same player. Ambient colour comes from the current cover. Lime marks transport, progress and selection. |
| Short reference, 6s–20s. Text replaces the artwork queue. | Lyrics enter above the timeline, retaining controls. The full Player provides a larger reading view. Line timestamps drive scrolling. TTML spans drive word emphasis. |
| Skerry, 3m32s–3m45s. A second item separates from the primary capsule. | A side bubble keeps the original camera position. A horizontal activity rail appears on expansion. |
| Dotly recording, 0s–25s. Playback and timed lyrics work but the queue can become small text boxes. | Exposed bitmap covers and readable content URIs are supported. Missing art gets a numbered, readable title. No generated covers ship in the app. |
| Dotly recording, 1m06s–1m25s. The notification banner and actions worked. | Each notification retains its key, priority, privacy rules and supplied actions. Content is measured before final placement. |
| Dotly recording, 1m37s–2m05s. Live mixes playback, status, red switches and controls. | Live opens on the active island. Settings owns access and activity visibility. Fit shows placement and live calibration. |

## Interaction decisions

- The operating system window moves to the union of the starting and ending bounds during a morph. The inner layout stays at its destination width. A camera gap stays clear in compact mode.
- Tapping a live track opens the full player. External sessions can supply their own launch action. Transport buttons are enabled from the active session's capabilities.
- Playback bars are an animation keyed to playback state. Dotly does not sample microphone audio.
- Online lyrics use the existing [lrc.red](https://lrc.red/api) search and TTML paths, then LRCLIB. Import stays available with online lookup disabled. The source credit links to lrc.red when its results are displayed.
- Paused timers and stopwatches remain available for Resume and Reset. Lamp failures report unavailability. Tethering opens Android settings. Notification and policy access are controlled by the phone.
- Physical camera placement, manufacturer touch routing, live lyric coverage, flash hardware and third-party notification actions require device checks. See [the device checklist](../TESTING.md).
