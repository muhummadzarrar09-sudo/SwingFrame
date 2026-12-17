# SwingFrame: The Ultimate Free AI Golf Coach

An on-device, completely free Android application for advanced golf swing analysis. Built to rival premium $50/month apps without ever sending data to the cloud or costing a dime in API fees.

## Core Philosophy
- **100% On-Device:** No cloud processing, no backend servers, no API costs.
- **Zero Subscriptions:** Everything is built directly into the app for free.
- **Privacy First:** Your terrible swings stay on your phone.

## MVP Features
1. **Precision Slow-Mo Engine:** Frame-by-frame scrubbable video playback with fps-accurate step controls.
2. **On-Device AI Tracking:** Uses local ML (ML Kit) to track joints, hand-path trails and swing planes — all offline.
3. **Swing Metrics Engine:** Auto-detects Address / Takeaway / Top / Impact / Finish and computes 14 biomechanical metrics (posture drift, shoulder & hip turn, X-factor, sway, tempo, …) rolled into a graded 0–100 swing score. See [docs/architecture/SWING_METRICS.md](docs/architecture/SWING_METRICS.md).
4. **Swing Tracking:** Every analysis is auto-saved to a local Progress log with score trends, stats and full report history.
5. **Swing Window Loop:** The detected swing window is auto-marked on the timeline — loop it, nudge the markers, and replay it hands-free.
6. **Ghost Mode Overlay:** Compare swings side-by-side or overlaid *(roadmap)*.
7. **Auto-Capture:** Set the phone on a tripod, AI detects the swing and auto-clips the video *(roadmap)*.

## Tech Stack
- Android Native (Kotlin)
- UI: Jetpack Compose
- Video: Media3 (ExoPlayer) with custom frame extraction
- AI: Google ML Kit Pose Detection (Running 100% offline) / TFLite
- Database: Room (Local SQLite)
