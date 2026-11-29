# Active Work Claims

> Read this before editing any file. See `PROTOCOL.md` for the rules.
> Claims expire 4 hours after the owner's last heartbeat.

| Agent | Since | Files / area | Task | Status |
|---|---|---|---|---|
| antigravity | 2026-11-29 11:56 | `agent/VideoProductionAgent.java`, `service/ProceduralLofiEngine.java`, `scripts/animate_scene.py` | 78/12/18 mix + 72 s foley stem + 72 s multi-action master loop | in-progress |
| antigravity | 2026-11-29 12:00 | `pipeline/ProductionPipelineService.java`, `controller/StreamController.java`, `service/ExactScheduleExecutionService.java`, `service/StreamScheduler.java`, `model/StreamSession.java` | YouTube metadata bundle + exact-time scheduling + scheduled execution | in-progress |
| antigravity | 2026-11-29 11:55 | `AGENTS.md`, `scripts/run_qa_suite.ps1` | workspace rules + QA suite | in-progress |
| opencode | 2026-11-29 12:20 | `service/VideoBundleService.java`, `controller/VideoBundleController.java`, `service/VideoBundleServiceTest.java` | per-video dated bundle folders (mp4 + 2 thumbnails + metadata + bundle.json) | committed `5e354c0` |
| opencode | 2026-11-29 12:20 | `docs/coordination/**`, `scripts/agent_sync.ps1` | agent coordination protocol | committed `5e354c0` |
| opencode | 2026-11-29 12:35 | `README.md`, `docs/PROJECT_STATE.md`, `docs/REFERENCE_VIDEO_ANALYSIS.md`, `docs/PREMIERE_RUNBOOK.md` | documentation refresh + 30-min premiere runbook | in-progress |

## Do not touch (owned elsewhere)

- `agent/VideoProductionAgent.java` — antigravity
- `service/ProceduralLofiEngine.java` — antigravity
- `scripts/animate_scene.py` — antigravity (72 s multi-action master loop)
- `pipeline/ProductionPipelineService.java` — antigravity
- `controller/StreamController.java` — antigravity (owns `/schedule`, `/metadata`)
- `service/ExactScheduleExecutionService.java` — antigravity
- `service/StreamScheduler.java`, `model/StreamSession.java` — antigravity
- `AGENTS.md` — antigravity authored; opencode appended one coordination section only

## Resolved conflicts

- **2026-11-29 12:06** — `POST /api/streams/{id}/schedule` was claimed by both agents.
  Antigravity's version in `StreamController` won; opencode removed its duplicate
  before committing. No ambiguous mappings.

## Free / unclaimed

- `service/FfmpegMediaService.java`
- `src/test/**` (add new tests, do not rewrite existing ones)
- ~~`README.md`~~ → claimed by opencode until the docs commit lands

## Handoff notes

- `README.md` was rewritten on 2026-11-29 to match the real codebase. The old version
  described Phase 1–5 only and omitted every media engine.
- New docs: `docs/PROJECT_STATE.md` (verified state + defects),
  `docs/REFERENCE_VIDEO_ANALYSIS.md` (measured benchmark),
  `docs/PREMIERE_RUNBOOK.md` (30-minute premiere procedure).
- **Broadcast is still unimplemented.** `ExactScheduleExecutionService` logs a
  sanitized RTMP command but never spawns FFmpeg. This is the largest remaining
  functional gap for "go live at X".
