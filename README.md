# Dotly

**Dotly** is a Dynamic Island experience for Android, designed first for Nothing phones.

A small, glanceable pill around the punch-hole camera that expands for the things that matter — music, calls, timers, charging and notifications — then quietly gets out of the way.

> Status: early development / planning. This repository is the home of the project; features below describe the planned scope.

## Why Dotly?

Nothing phones have a distinctive design language — clean, monochrome, dot-matrix inspired. Dotly aims to bring a Dynamic Island-style interaction model to Android in a way that feels native to Nothing OS instead of like an iOS clone.

## Planned features

- **Now playing** — album art, track info and playback controls in an expanding island
- **Calls** — incoming and ongoing call status at a glance
- **Timers & stopwatch** — live countdown without opening the Clock app
- **Charging** — battery level and charging state animation
- **Notifications** — compact, tappable alerts that expand on touch
- **Smooth morphing animations** — the island grows, shrinks and splits fluidly between states
- **Customization** — position, size, corner radius, colors and which apps can use the island
- **Nothing-first tuning** — aligned to the punch-hole camera placement on Nothing Phone (1), (2), (2a), (3a) and newer models

## Tech stack (planned)

- Kotlin
- Jetpack Compose
- Android overlay / accessibility-based rendering for the island UI
- Notification Listener Service for media and notification state

## Roadmap

- [ ] Project scaffolding (Android app module, Compose setup)
- [ ] Static island overlay aligned to the camera cutout
- [ ] Expand/collapse animations
- [ ] Media playback state (now playing)
- [ ] Charging and battery events
- [ ] Timer / stopwatch integration
- [ ] Call state handling
- [ ] Settings screen for customization
- [ ] Per-device tuning for Nothing phones
- [ ] First public release (APK)

## Contributing

Issues and pull requests are welcome. If you own a Nothing phone, device-specific feedback (camera position, cutout size, Nothing OS version) is especially helpful.

## License

This project is licensed under the [MIT License](LICENSE).
