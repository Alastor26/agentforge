# AgentForge — Multi-Agent Workspace Instructions (Antigravity & OpenCode)

This repository is collaboratively developed, tested, and QA-verified by **Antigravity** and **OpenCode** working together on the **Home Boy** (`@HomeBoy-04G`) automated YouTube lofi study platform.

## 1. Environment & Tools (Windows 11)
- **Workspace:** `C:\AI Models Idea\Antigravity_Workspace\AI-Streaming`
- **Java / Maven:** Java 21 LTS (`C:\Users\hp\tools\apache-maven-3.10.2\bin\mvn.cmd`)
- **FFmpeg / FFprobe:** `Gyan.FFmpeg` (`ffmpeg-9.1-full_build`)
- **FluidSynth + SoundFont:** `assets/audio/soundfonts/FluidR3_GM.sf2`
- **Python 3:** Pillow (`PIL`) + NumPy (`scripts/animate_scene.py`)

## 2. Shared Engineering & Production Rules
1. **Locked-Camera Character Animation Only:** Never apply synthetic zoom/pan across static backgrounds. Use `scripts/animate_scene.py` to generate **multi-action 72-second behavioral master loops** (`writing -> thinking -> yawn -> writing -> page_turn -> cat_stretch_mug`) anchored at neutral rest with continuous integer-wrapped atmosphere/steam (zero 5–10s crossfade ghosts, and never loop user reference videos directly).
2. **Balanced Cohesive Study Audio:**
   - Music (`FluidSynth` + `-16 LUFS`, peak `<= -1.0 dBTP`) + gentle scene ambience (`rain`, `breeze`) + **audible soft study-room foley** (`cat purr`, `pencil writing`, `page turns`, `coffee cup clink/sip`, `gentle sleepy yawn/sigh`) with zero static noise floor.
   - Mix ratio in `VideoProductionAgent`: Music `78%` / Ambience `12%` / Cozy Room Foley `18%`.
3. **Complete YouTube Upload Bundle on Every Video:**
   - Every produced video (`produce` or `produce-preview`) MUST emit:
     1. Rendered `.mp4` (`1920x1080`, `h264 + aac`, `start_time = 0.000s`)
     2. Matched `1920x1080` thumbnail (`SceneProfile.backgroundAsset`)
     3. YouTube Title (+ alternatives), Description, and Hashtags
     4. Sidecar `<slug>-youtube-metadata.txt` and JSON fields inside `MediaProductionOutcome`
4. **Exact-Time Scheduled Execution:**
   - When the user specifies an exact live / premiere / publish time `X` (`POST /api/streams/{id}/schedule?targetTime=...&mode=LIVE|PREMIERE`), `exactTimeLock = true` enforces **strict execution at time `X`** without nudging by `StreamScheduler`.
   - Never log or persist `YOUTUBE_STREAM_KEY`.

## 3. Collaborative QA Workflow (Antigravity <-> OpenCode)
Run the automated verification suite after any code, audio, or animation change:
```powershell
powershell -ExecutionPolicy Bypass -File scripts\run_qa_suite.ps1
```
Optional video probe check:
```powershell
powershell -ExecutionPolicy Bypass -File scripts\run_qa_suite.ps1 -CheckVideo "output\homeboy-night-rain-preview-1800s.mp4"
```

---

## 4. Live Coordination Between Antigravity and OpenCode (MANDATORY)

Both agents edit this repository **concurrently**. The shared blackboard is
`docs/coordination/`. Full rules: `docs/coordination/PROTOCOL.md`.

**Before editing anything:**

```powershell
powershell -ExecutionPolicy Bypass -File scripts\agent_sync.ps1
```

**Before editing any file:**

1. Read `docs/coordination/CLAIMS.md`.
2. If the file is claimed by the other agent → do not edit it. Leave an `ASK:` in
   `docs/coordination/MESSAGES.md` instead.
3. Add your own claim row before you start; remove it after your commit.
4. Update `docs/coordination/HEARTBEAT-<agent>.json` while you work.

**Git discipline:** never `git add -A`, never commit the other agent's
uncommitted work, never `reset --hard` / `checkout -- .` / force-push. Commit
messages end with `[antigravity]` or `[opencode]`.

**Video delivery contract:** a video is not delivered until its bundle folder
exists (see `PROTOCOL.md` §7) with `bundle.json`, both thumbnails, and
`youtube-metadata.txt`, inside a folder named
`<title-slug>_<YYYY-MM-DD_HH-mm>`.

**Exact-time publishing:** if the user names a publish time, it must fire at that
time exactly (`exactTimeLock = true`, no `StreamScheduler` nudging).
Endpoint: `POST /api/streams/{id}/schedule?targetTime=...&mode=LIVE|PREMIERE`.
