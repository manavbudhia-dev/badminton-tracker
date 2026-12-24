# Badminton Tracker

A Wear OS app that detects badminton shots from wrist motion during a match, with a companion phone app for reviewing sessions. Written in Kotlin with Jetpack Compose.

## What it does

- **Shot detection:** reads linear acceleration and gyroscope data, detects each swing and labels it smash, clear or drop.
- **Swing speed:** estimates speed from peak wrist acceleration, using a calibration line you can adjust.
- **Rallies and serves:** groups shots into rallies, using serve detection with a time-gap fallback.
- **Heart rate recovery:** tracks how far heart rate drops between rallies.
- **Session history:** stores sessions and a per-shot log on the watch with Room.
- **Phone sync:** sends summaries through the Wear OS Data Layer, which keeps retrying if the phone is out of range.
- **Quick start:** a watch tile starts a session in one tap.

## How it works

```
accelerometer + gyroscope -> SmashDetector -> ShotClassifier -> RallyTracker -> Room -> phone app
                                              (or TFLite model)
```

- Tracking runs in a foreground service with Health Services, so it continues when the screen turns off.
- Shots are classified with thresholds by default. If `app/src/main/assets/shot_classifier.tflite` exists, the app uses that TensorFlow Lite model instead. No trained model is included.

## Limits

The watch sits on the wrist, so it cannot measure real shuttlecock speed. Speed is an estimate, and it is only a rough one until calibrated.

## Project layout

| Folder | Contents |
| --- | --- |
| `app/` | Wear OS app (min SDK 30) |
| `phone/` | Companion Android app (min SDK 26): sessions, shot log, trends |

## Build

Needs JDK 17, the Android SDK and Gradle 8.10.

```bash
gradle :app:assembleDebug :phone:assembleDebug
```

GitHub Actions builds both debug APKs on every push to `main` and attaches them to the run.
