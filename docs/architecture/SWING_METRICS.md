# Swing Metrics & Tracking Engine

This document describes the analysis pipeline that powers the AI Swing Report
and the Progress (swing tracking) tab.

## Pipeline

```
Import video
   │
   ▼
PASS 1 — COARSE SCAN ────────────────────────────────────────────
   • Pose (ML Kit Accurate) every ≥150 ms, frames downscaled to 384 px
   • Builds a smoothed "hand height" signal over the whole clip
   • Phase detection locates: address → top → impact (+ padding)
   ▼
PASS 2 — FINE SCAN (swing window only) ──────────────────────────
   • Pose at the video's real frame rate (33 ms @30fps), 720 px max
   • Only the detected window (±1.5 s / +2.2 s) is scanned
   • Fallback: bounded full-clip scan (≤ 2400 samples) if no swing found
   ▼
ANALYSIS (SwingAnalyzer) ────────────────────────────────────────
   • All angles computed in aspect-corrected space (x × width/height)
   • 5 phases, 14 metrics, 4 category scores, flaw diagnostics
   ▼
OUTPUT
   • Skeleton cache for scrubbing / overlays
   • SwingReport → AI Swing Report sheet
   • Auto-saved SwingHistoryEntry → Progress tab (local JSON)
```

## Detected phases

| Phase        | Detection (smoothed hand-height signal)          |
|--------------|---------------------------------------------------|
| ADDRESS      | Lowest hands in the first third of the clip       |
| TAKEAWAY     | First 15% rise of hand travel after address       |
| TOP          | Highest hands after address                       |
| IMPACT       | Hands lowest again after top                      |
| FINISH       | Hands rise again after impact (else clip end)     |

## Metrics

| Metric                  | Unit             | Method                                              |
|-------------------------|------------------|-----------------------------------------------------|
| Spine @ address/impact  | ° from horizontal| Mid-shoulder → mid-hip inclination                  |
| Posture drift           | °                | Impact spine angle − address spine angle            |
| Shoulder turn (est.)    | °                | `acos(shoulderWidth_top / shoulderWidth_address)` — foreshortening |
| Hip turn (est.)         | °                | Same method on hip width                            |
| X-Factor                | °                | Shoulder turn − hip turn                            |
| Body sway               | shoulder-widths  | Lateral mid-shoulder shift (top vs address) / shoulder width |
| Head shift / drop       | shoulder-widths  | Nose movement normalized by shoulder width          |
| Lead elbow @ top        | °                | Interior angle at the lead elbow                    |
| Hand path angle         | °                | Address lead wrist → top lead wrist steepness       |
| Tempo                   | ratio            | Backswing ms ÷ downswing ms (tour ≈ 3:1)            |
| Backswing / downswing   | ms               | Phase timestamps                                    |

## Scoring

Four pillars, each 0–100, averaged into the overall swing score:

* **Posture** — spine-angle drift ≤5° = 100, ≤12° = 78, worse = 55
* **Stability** — penalties for sway (>0.5 / >1.0 shoulder-widths) and head shift
* **Rotation** — estimated shoulder turn ≥85° = 100, ≥70° = 88, ≥55° = 72, else 55
* **Tempo** — 2.5–3.5:1 = 100, 2.0–4.0:1 = 85, 1.5–4.5:1 = 70, else 50

Grade bands: A ≥90, B ≥80, C ≥70, D ≥55, F below.

## Swing tracking (Progress tab)

* Every valid analysis auto-saves a `SwingHistoryEntry` (deduped per
  video + score + address timestamp) to `filesDir/swing_history.json` via
  `SwingHistoryStore` — pure `org.json`, no extra dependencies, fully offline.
* The Progress tab shows: session count / average / best score, a score
  trend sparkline, per-swing cards (score badge, top flaw, metric chips)
  and a full report dialog for any entry.
* Entries can be deleted individually or cleared entirely.
