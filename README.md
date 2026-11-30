# AI-Streaming — AgentForge Platform

**Automated anime lofi study livestream production for the YouTube channel [Home Boy](https://www.youtube.com/channel/UC_dO3Gm0xf5nHG3-3KD_yfQ).**

Java-first orchestration + FFmpeg media assembly + procedural audio + layered 2D scene animation.
Designed so that after one-time setup, a stream is prepared and broadcast without manual editing.

- **Repository:** https://github.com/Alastor26/agentforge
- **Local workspace:** `C:\AI Models Idea\Antigravity_Workspace\AI-Streaming`
- **Core character:** "Home Boy" — male student, navy sweatshirt, over-ear headphones, writing at a desk

> **This README is the permanent handoff document.** It is maintained jointly by
> **Antigravity** and **OpenCode**. Any model picking this project up should be able to
> continue from this file plus `docs/PROJECT_STATE.md` and `git log`.

---

## Current State (2026-11-29)

| Item | Value |
|---|---|
| Local HEAD | `5e354c0` — per-video YouTube bundle folders + agent coordination protocol |
| Last full green suite | `a46dc72` — 19/19 tests |
| Test methods defined | 28 |
| Verified in this session | 5/5 `VideoBundleServiceTest`, Spring context load, `mvn compile` |
| Working tree | Antigravity WIP (9 modified files, uncommitted) |
| Delivered media | `output/homeboy-night-rain-preview-300s.mp4` (5 min, 1920×1080, 30 fps, AAC) |
| GitHub | behind local by 1 commit (not yet pushed) |

**Two agents edit this repo concurrently.** Read `docs/coordination/PROTOCOL.md`
and `docs/coordination/CLAIMS.md` before touching any file. Run
`scripts\agent_sync.ps1` first.

---

## Environment (verified on this machine)

| Tool | Version | Notes |
|---|---|---|
| Java (Temurin) | 21.0.10 LTS | on PATH |
| Maven | 3.10.2 | `C:\Users\hp\tools\apache-maven-3.10.2\bin` |
| FFmpeg / FFprobe | 9.1-full_build (Gyan) | on PATH; `h264_nvenc` available |
| SQLite | 3.47.1 | embedded, `config/agentforge.db` |
| Python 3 | Pillow + NumPy | `scripts/animate_scene.py` |
| FluidSynth | via SoundFont path | `assets/audio/soundfonts/FluidR3_GM.sf2` (145 MB) |
| OBS Studio | **not installed** | broadcasting is FFmpeg RTMP for now |
| Hardware | HP Victus 15 — i5-12450H, GTX 1650 4 GB VRAM, 8 GB RAM | no local video-model inference |

---

## What Actually Works (verified in code)

**Orchestration & persistence**
- Spring Boot 3.4.1 app, JPA + SQLite, seeded scenes / characters / stream profiles.
- 10-stage production pipeline with per-stage status, retry and resume
  (`ProductionSupervisor`, `ProductionPipelineService`).
- Time-aware scene selection by local hour + season (5 profiles).
- SEO title / hashtag generation, peak-hour scheduling analysis.

**Media**
- `FfmpegMediaService` — loop creation, multi-track audio stitching with 3 s
  crossfades, elapsed-timer overlay, exact-duration assembly, ffprobe metadata.
- `scripts/animate_scene.py` v5 — layered 2D scene animator: elastic mesh warps
  for torso/head/hand/cat/leaves, eyelid blink rig, window-masked rain/petals/dust,
  mug steam, lamp + laptop glow. Renders 1920×1080 loops piped straight to FFmpeg.
- `ProceduralLofiEngine` — procedural WAV synthesis (music, ambience, foley) with
  seeded reproducibility; EBU R128 normalisation to −16 LUFS via `AudioQualityValidator`.
- `SoundFontLofiService` — MIDI composition rendered through FluidSynth + GM SoundFont.

**Delivery & broadcast prep**
- `QualityAssuranceAgent` — duration, resolution, codec checks on rendered media.
- `StreamingAgent` — RTMP readiness checks + sanitized command builder (no key logging).
- `ExactScheduleExecutionService` — `@Scheduled(5000)` exact-time trigger loop.
- `VideoBundleService` — per-video dated YouTube upload bundle (see below).

---

## What Does **Not** Work Yet (honest gaps)

1. **Character articulation.** `animate_scene.py` warps rectangles of a *single
   flattened illustration*. There is no skeleton, no joint chain, no pose library.
   The writing hand shears and the pen ghosts at the peak of its cycle. This is the
   main visual gap against the reference clip.
2. **The base art is derived from the reference video.** Measured correlation
   **0.961** between `assets/animations/layers/night-rain/base_room.png` and frame 0
   of the supplied reference. We are animating a near-copy of that still, not a
   newly authored scene.
3. **Loop repetition.** The current master loop is ~13.3 s and repeats ~22 times in
   a 5-minute video. A 72 s multi-action loop is in progress (Antigravity).
4. **Frame-rate mismatch.** Loops render at 24 fps into a 30 fps container →
   uneven frame duplication (judder).
5. **Broadcasting is not implemented.** `ExactScheduleExecutionService` logs a
   sanitized RTMP command and flips status to `LIVE`; it never spawns FFmpeg.
   Nothing is actually pushed to YouTube.
6. **Audio dynamics are flat.** Measured final mix: −17.2 LUFS, **LRA 1.7 LU**.
   Loudness is acceptable; dynamic range is not.
7. **No web UI.** REST only.

---

## Architecture (actual, not aspirational)

```text
src/main/java/com/aistreaming/agentforge/
├── AgentForgeApplication.java          Spring Boot entry + @EnableScheduling
├── agent/
│   ├── Agent.java                      base interface
│   ├── PlannerAgent.java               requirement validation → ProductionPlan
│   ├── CreativeDirectorAgent.java      visual continuity brief, overlay specs
│   ├── VideoProductionAgent.java       loop + audio + assembly orchestration
│   ├── QualityAssuranceAgent.java      ffprobe-based media checks
│   └── StreamingAgent.java             RTMP readiness + sanitized command
├── config/
│   ├── AgentForgeProperties.java       typed agentforge.* config
│   └── SeedDataInitializer.java        seeds scenes, character, stream
├── controller/
│   ├── HealthController.java           /api/health
│   ├── StreamController.java           streams, scenes, audio, schedule, metadata
│   └── VideoBundleController.java      produce-bundle, bundles
├── model/                              StreamSession, SceneProfile, AudioTrack,
│                                       StreamCharacter, PipelineStage, ThemeAudioProfile
├── pipeline/
│   ├── ProductionSupervisor.java       stage transitions, retries
│   └── ProductionPipelineService.java  10-stage lifecycle + metadata bundle
├── repository/                         5 Spring Data JPA repositories
└── service/
    ├── TimeAwareSceneSelector.java
    ├── StreamTitleGenerator.java
    ├── StreamScheduler.java
    ├── AudioLibraryService.java
    ├── MediaToolHealthService.java
    ├── FfmpegMediaService.java
    ├── ProceduralLofiEngine.java
    ├── SoundFontLofiService.java
    ├── AudioQualityValidator.java
    ├── ExactScheduleExecutionService.java
    └── VideoBundleService.java
```

Media assets:

```text
assets/
├── characters/       channel logo, banner, watermark, reference image
├── backgrounds/      per-scene stills (night_rain_study.jpg, …)
├── animations/       <scene>.mp4 master loops + layers/<scene>/base_room.png
├── audio/
│   ├── lofi-hiphop/<scene>/*.m4a     licensed music
│   ├── ambience/<scene>/*.m4a        rain, breeze
│   ├── foley/study-room-foley.m4a    cat, writing, pages, coffee, yawn
│   └── soundfonts/FluidR3_GM.sf2
```

---

## Production Pipeline (10 stages)

```text
REQUIREMENTS → PLANNING → ASSET_PREPARATION → ANIMATION_AUDIO
     → VIDEO_ASSEMBLY → QUALITY_ASSURANCE → USER_APPROVAL
     → STREAM_CONFIGURATION → BROADCASTING → MONITORING
```

Each stage persists its own status, retry count, notes and error, so a failed
production resumes from the failed stage rather than restarting.

---

## Video Delivery Contract

A video is **not delivered** until its bundle folder exists:

```text
output/<title-slug>_<YYYY-MM-DD_HH-mm>/
├── <title-slug>.mp4
├── thumbnail-1280x720.jpg          YouTube required size
├── thumbnail-1920x1080.jpg
├── youtube-metadata.txt            title + alternatives + description + hashtags
├── <title-slug>-youtube-metadata.txt   sidecar (QA-suite compatible)
└── bundle.json                     machine-readable record
```

```powershell
POST /api/streams/{id}/produce-bundle?preview=true&seconds=1800
GET  /api/bundles
```

The folder name carries the **publish date and time**, so a bundle is
self-identifying months later.

---

## Exact-Time Publishing

```powershell
POST /api/streams/{id}/schedule?targetTime=2026-11-30T20:00&mode=PREMIERE
```

Stores the requested time verbatim with `exactTimeLock = true`; `StreamScheduler`
is never allowed to nudge it. `ExactScheduleExecutionService` polls every 5 s and
triggers at the first tick at or after the target.

**Limitation:** the trigger currently only records intent — it does not spawn an
RTMP push. See "What Does Not Work Yet" #5.

---

## Build, Test, Run

```powershell
$env:PATH += ";C:\Users\hp\tools\apache-maven-3.10.2\bin"
cd "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"

mvn test                 # full suite
mvn spring-boot:run      # starts on :8080
```

Full QA suite (Maven + loop probe + metadata sidecar):

```powershell
powershell -ExecutionPolicy Bypass -File scripts\run_qa_suite.ps1
powershell -ExecutionPolicy Bypass -File scripts\run_qa_suite.ps1 -CheckVideo "output\<bundle>\<video>.mp4"
```

Agent coordination report:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\agent_sync.ps1
```

---

## REST API

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` | DB counts, FFmpeg toolchain status |
| GET | `/api/streams` | list stream configurations |
| POST | `/api/streams` | create stream + pipeline stages |
| GET | `/api/streams/{id}` | stream + stage status |
| POST | `/api/streams/{id}/plan` | planning handoff |
| POST | `/api/streams/{id}/produce` | full render + QA |
| POST | `/api/streams/{id}/produce-preview` | short preview render |
| POST | `/api/streams/{id}/produce-bundle` | render + dated YouTube bundle |
| GET | `/api/bundles` | list delivered bundles |
| POST | `/api/streams/{id}/approve` | explicit user sign-off |
| POST | `/api/streams/{id}/schedule` | lock exact publish time |
| GET | `/api/streams/{id}/metadata` | title/description/hashtags/thumbnail |
| GET | `/api/streams/{id}/broadcast-readiness` | RTMP pre-flight blockers |
| GET | `/api/streams/preview-now` | scene + title + schedule for this instant |
| GET | `/api/scenes` · `/api/characters` | catalogues |
| GET/POST | `/api/audio` · `/api/audio/generate` · `/api/audio/library` | audio library |

---

## Scene Profiles

| Window | Season | Profile | Mood |
|---|---|---|---|
| 20:00–06:00 | any | `night-rain` | rainy night, warm lamp, cool city |
| 06:00–11:00 | spring/summer | `day-spring-morning` | soft morning light, blossom petals |
| 11:00–17:00 | spring/autumn | `day-spring` | bright daylight, blossoms |
| 11:00–17:00 | summer | `day-summer-bright` | high sun, lush green |
| 17:00–20:00 | any | `evening-golden-hour` | warm dusk, city silhouette |

---

## Reference Benchmark

`Boy_writing_and_cat_sleeping_a76a8530_1080p.mp4` — 1920×1080, 24 fps, 190 frames,
7.93 s, H.264 + AAC 48 kHz stereo.

Measured: motion peaks at **3.2–5.3 s** (a page turn), otherwise near-still
(31/189 frames below 0.5 mean frame-difference). Camera locked. Rain confined to
the window mask. Audio is quiet room tone (−39.5 LUFS, LRA 5.2) — not music.

Full analysis: `docs/REFERENCE_VIDEO_ANALYSIS.md`.

---

## Roadmap to the 30-Minute Premiere

1. **Articulated character rig** — sliced layers + forward kinematics
   (shoulder→elbow→wrist→pen), pen tip constrained to the notebook, procedural
   ink reveal. Replaces mesh warping.
2. **Multi-action master loop** — 72 s behavioural cycle, 30 fps, seamless.
3. **Foley synchronised to visuals** — cat purr, pencil, page turn, mug clink, sip, yawn.
4. **Real broadcaster** — FFmpeg RTMP push with `-stream_loop -1`, process
   monitoring, auto-restart, dry-run mode.
5. **Automated visual QA** — frozen-frame detection, hand/pen coherence, loop seam.

Runbook: `docs/PREMIERE_RUNBOOK.md`.

---

## Working With Two Agents

- Shared blackboard: `docs/coordination/` (`PROTOCOL.md`, `CLAIMS.md`, `MESSAGES.md`).
- Claim a file before editing it; never commit the other agent's uncommitted work.
- Commit messages end with `[antigravity]` or `[opencode]`.
- Never `git add -A`, never `reset --hard`, never force-push.

---

## Change Log

| Commit | Agent | Change |
|---|---|---|
| `5e354c0` | opencode | per-video dated YouTube bundle folders + agent coordination protocol |
| `a46dc72` | antigravity | realistic ROI elastic scene animator v5, seamless loop prep, audio QA trim |
| `61066aa` | antigravity | SoundFont FluidSynth lofi MIDI engine + layered 2D scene animator |
| `2dc682e` | antigravity | remove camera pan/zoom, support animated MP4 loops |
| `709e322` | antigravity | multi-angle breathing camera loop + soothing audio engine |

---

*Last updated: 2026-11-29 · maintained by Antigravity + OpenCode*


## Day-spring Flow Premiere

The target is a 30-minute Home Boy study session. Hydrogen assembles the 60-second review cut. Codex reviews picture and audio, and the channel owner approves the preview before long-form rendering.

**Primary repeatable shot** — [10-quiet-reading-base.mp4](clip-library/day-spring/sources/10-quiet-reading-base.mp4). Return to this quiet reading pose between selected actions. Check the end-to-start join at playback speed before repeating it. Space recognizable gestures, particularly the coffee sip, well apart.

The [source inventory](clip-library/day-spring/sources.json) contains all ten original Flow exports with SHA-256 checksums. Each has 188 picture frames at 24 fps. Keep the original downloads intact. Use writing (01, 05, 08), coffee (03), the resting cat (04) and laptop notes (06) when pose and framing match. Review the selected trim of the page turn (02), window glance (07) and posture shift (09) individually. The full takes contain hand, foreground or anatomy defects.

Discard every source audio stream. Mix continuous project instrumental music with barely audible spring breeze underneath. Check headphone playback for voices, abrupt level changes or distracting hiss. Preserve required source attribution and visible watermarks. Review cuts for duplicated outlines, camera jumps and continuity of the pen, page, cup and cat. Package the final MP4 with thumbnails, metadata and a checksum for the owner's review.
