# Project State — verified facts only

> Updated 2026-11-29 by **opencode**. Every claim here was checked against source,
> git history, or measured media. Anything unverified is marked **[UNVERIFIED]**.

---

## 1. Where the project stands

| | |
|---|---|
| HEAD | `5e354c0` (opencode) |
| Remote | `origin/master` = `a46dc72`, **1 commit behind local** |
| Tests defined | 28 `@Test` methods |
| Last full green run | 19/19 at `a46dc72` (antigravity) |
| Verified this session | `mvn compile` clean · 5/5 `VideoBundleServiceTest` · Spring context loads |
| Uncommitted | antigravity WIP: 9 modified files + `AGENTS.md`, `run_qa_suite.ps1`, `ExactScheduleExecutionService.java` |

## 2. Delivered media (real files on disk)

| File | Duration | Size | Notes |
|---|---|---|---|
| `output/homeboy-night-rain-preview-300s.mp4` | 300 s | 169 MB | 1920×1080, 30 fps, AAC 44.1 kHz. **Published as the first 5-min promo.** |
| `output/stream-2-evening-golden-hour.mp4` | 600 s | 359 MB | earlier 10-min test render |
| `output/homeboy-night-rain-preview-57s.mp4` | 57 s | 29 MB | earlier short test |
| `assets/animations/night-rain.mp4` | 13.33 s | 14.9 MB | 24 fps master loop, 320 frames |

Measured audio on the 300 s render: **−17.2 LUFS, LRA 1.7 LU, true peak −2.6 dBFS**.

## 3. Known defects, with evidence

| # | Defect | Evidence | Owner |
|---|---|---|---|
| 1 | Writing hand/pen shears and ghosts | frame diff at 5.6–6.4 s of the 300 s render; pen edge doubles | animation (antigravity) |
| 2 | Base art derived from reference video | 0.961 pixel correlation, base_room.png vs reference frame 0 | asset (unassigned) |
| 3 | Loop repeats identically 22.5× in 5 min | 300 ÷ 13.33 | antigravity (72 s loop in progress) |
| 4 | 24 fps loop in 30 fps container | `ffprobe`: asset 24/1, output 30/1 | antigravity |
| 5 | Broadcast not implemented | `ExactScheduleExecutionService` logs a command, never spawns FFmpeg | **unassigned** |
| 6 | Flat audio dynamics | LRA 1.7 LU on final mix | antigravity (foley/mix WIP) |
| 7 | Metadata emoji mojibake in old file | `dYO�,?` in `homeboy-night-rain-preview-300s-metadata.txt` | fixed by `VideoBundleService` (UTF-8) |

## 4. What is genuinely reusable

- `FfmpegMediaService` — loop, crossfade audio stitch, timer overlay, assembly, probe. **Stable.**
- `AudioQualityValidator` — R128 normalisation + trim. **Stable.**
- `VideoBundleService` — dated bundle delivery. **New, tested.**
- `ProceduralLofiEngine` — seeded synthesis; foley timeline being extended.
- `animate_scene.py` — mesh-warp animator. **Reusable but architecturally limited.**

## 5. Next actions, in priority order

1. **Land antigravity's WIP** (foley stem, 78/12/18 mix, 72 s loop, exact schedule,
   metadata bundle). Verify with `run_qa_suite.ps1` before committing.
2. **Fix fps conformance** — render loops at 30 fps, or output at 24 fps. Cheap, visible.
3. **Implement the real broadcaster** — `FfmpegBroadcastService`:
   `ffmpeg -re -stream_loop -1 -i <bundle mp4> -c:v libx264 -c:a aac -f flv <rtmp>`,
   process supervision, auto-restart, `--dry-run` default.
4. **Articulated rig** — replaces mesh warping. See `PREMIERE_RUNBOOK.md` §3.
5. **Automated visual QA** — frozen-frame count, hand-region coherence, loop seam diff.

## 6. File index for a fresh agent

Read in this order:

1. `README.md` — architecture and contract
2. `docs/coordination/PROTOCOL.md` — how not to collide with the other agent
3. `docs/coordination/CLAIMS.md` — who owns what right now
4. `docs/PREMIERE_RUNBOOK.md` — the 30-minute premiere procedure
5. `docs/REFERENCE_VIDEO_ANALYSIS.md` — quality benchmark data
6. `pipeline/ProductionPipelineService.java` — the orchestration spine
7. `service/FfmpegMediaService.java` — the media primitives
8. `scripts/animate_scene.py` — the animation engine

## 7. Unverified / open questions

- **[UNVERIFIED]** licence provenance of the five `rainy-night-study-track-*.m4a` files.
- **[UNVERIFIED]** whether YouTube accepts a 5-minute "study with me" as non-repetitive content.
- **[UNVERIFIED]** GTX 1650 NVENC throughput while simultaneously rendering — needs measurement.
- **[UNVERIFIED]** whether the 72 s loop currently in progress lands at 24 or 30 fps.
