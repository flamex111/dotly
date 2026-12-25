# Dotly feature report — 0.2.0-test

Sach: code + CI build verify hota hai; phone par Krishna ka test hi final proof
hai. Neeche classification usi hisab se hai.

## Fully working (code-complete, device test pending)
- Overlay island (WindowManager, foreground service), compact/expanded/alert,
  morph animation, tap expand, long-press collapse, haptics.
- Camera detection: DisplayCutout with layoutInDisplayCutoutMode=ALWAYS
  (purana NONE bug isi ka tha — window cutout area me opt-in hi nahi tha),
  Nothing model profile fallback, X/Y/width/height/radius calibration.
- Music MediaSession: art, title, artist, progress, prev/play/next real controls.
- Lyrics: lrc.red search + /s/{ISRC}.ttml (Wavr reference), strict matching,
  TTML syllable parse, word sweep karaoke, LRCLIB fallback, 12h cache,
  attribution in UI, tap-to-seek, album-colour background.
- Timer/stopwatch monotonic + laps + completion alert.
- Battery/charging/low/saver, torch real toggle, calendar next event.
- Premium monochrome UI, onboarding, settings, per-activity toggles, themes.

## Partially supported
- Navigation: Maps/Waze notification text par nirbhar; ETA/distance utna hi
  jitna notification deta hai. Tap Open app kholta hai.
- Calls: caller + notification actions; accept/decline sirf tab jab dialer
  notification me buttons de (Android restriction).
- Weather: Open-Meteo real data, lekin last-known location chahiye;
  rain timing hourly probability se hai, minute-level nahi.
- Hotspot: status real, toggle Android restricted — settings khulta hai.
- DND toggle: policy access grant ke baad hi.
- Bluetooth/headset/charging/flight-mode alerts: broadcast-based.

## Requires permission
Overlay, notification access, DND policy, calendar, coarse location,
post-notifications, Bluetooth connect.

## Not supported / not done yet
- Lock-screen island (Android security), payment-app auto-hide,
  per-app notification picker UI (toggle storage ready, UI pending),
  volume/screenshot/recording/clipboard activities, ride/delivery parsing,
  release signing (testing build only, Krishna ke bolne par release).
