# Dotly feature report — 0.3.0-test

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

## 0.3.0 critical fix (Krishna device test ke baad)
Root causes mile aur fix hue:
- Device card Detecting/0x0: Compose me `refresh` likha jata tha, padha kabhi
  nahi, aur `dev` ek baar ka stale read tha — card freeze tha. Ab synchronous
  first detection + 700ms state polling; fake zero values hata diye.
- Island floating pill tha: position gravity-centre + status-bar fraction thi,
  camera se koi lena-dena nahi. Ab geometry cutout rect se banti hai — island
  camera par vertically centred, camera black shape ke andar merge, compact
  content camera ke dono side split (left slot / camera gap / right slot),
  left-punch par camera se right grow, right-punch par left grow.
- Expanded alag card jaisa tha: ab x/y/width/height ek saath morph
  (overshoot spring), expanded top me camera merged, content uske neeche.
- Tap-outside collapse nahi tha: FLAG_WATCH_OUTSIDE_TOUCH + ACTION_OUTSIDE.
- Activity buttons island band ho toh kuch dikhate nahi the: ab pehle island
  start, phir activity. Stop island button + calibration reset add.
- Toggle/slider stale state (remember bina value key) fix.

Acceptance: CI build pass hona chahiye; camera merge, device values, buttons
aur tap-outside ka final proof Krishna ke Phone (2a) test se hi hoga.
