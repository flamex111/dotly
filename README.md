# Dotly — Dynamic Island for Nothing phones

Every camera. One island. **Testing build — release nahi abhi.**

Premium monochrome Dynamic Island for Nothing Phone (1), (2), (2a), (2a) Plus,
(3a), (3a) Pro, (3) and future models. Camera cutout auto-detected with
DisplayCutout + device-profile fallback + manual X/Y calibration.
Left / centre / right punch, notch and no-cutout layouts.

Real features, no fake data:
- Music via MediaSession (Spotify, YouTube Music, Wavr, JioSaavn, local players)
  with working prev / play-pause / next, album art, progress.
- Karaoke lyrics: lrc.red first (Apple TTML, syllable timing — same approach as
  Wavr), LRCLIB fallback. Word sweep, current bright / next dim, tap line to seek.
- Navigation + calls + alarms + downloads from real notifications.
- Timer / stopwatch (monotonic, laps), battery + charging, torch (CameraManager),
  DND (policy access), hotspot status, calendar (Calendar Provider),
  weather (Open-Meteo, real location — never hardcoded).

Test APK: GitHub Actions artifact `dotly-test-apk`. No release is published
until Krishna says so after device testing.

Docs: [FEATURE-REPORT.md](docs/FEATURE-REPORT.md) · [TESTING.md](TESTING.md)

Lyrics data credited to lrc.red; weather by Open-Meteo.
