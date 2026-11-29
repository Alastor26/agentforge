# 30-Minute Premiere Runbook

Target: a **30-minute YouTube premiere** that starts at an exact user-specified
time, with a complete upload bundle, verified audio, and no manual editing.

Owner split: **antigravity** = animation + audio engines · **opencode** = bundle +
QA + broadcast · **user** = final approval + publish time.

---

## 0. Definition of done

A premiere is ready when **all** of these are true:

| # | Gate | Pass condition |
|---|---|---|
| 1 | Video | 1920×1080, **30 fps**, h264, duration 1800 s ±1 s |
| 2 | Frame-rate consistency | source loop fps == output fps |
| 3 | Audio | AAC 44.1/48 kHz stereo, −16 ±1 LUFS, true peak ≤ −1.0 dBTP, **LRA ≥ 4 LU** |
| 4 | Foley | cat purr, writing, page turn, mug clink, sip all audible; no static noise floor |
| 5 | Motion | no frozen segment > 2 s outside intentional stillness; hand/pen never separates |
| 6 | Loop | no visible seam at loop boundary; ≥ 3 distinct actions per 72 s |
| 7 | Bundle | folder `<title-slug>_<YYYY-MM-DD_HH-mm>/` with mp4, 2 thumbnails, metadata, bundle.json |
| 8 | Schedule | `exactTimeLock = true`, resolved time == requested time |
| 9 | Broadcast | RTMP push verified in dry-run; stream key present in env |

If any gate fails → **do not publish**. Fall back to the previous approved bundle.

---

## 1. T−24h — produce the bundle

```powershell
$env:PATH += ";C:\Users\hp\tools\apache-maven-3.10.2\bin"
cd "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"
mvn spring-boot:run
```

Then, with the stream id from `GET /api/streams`:

```powershell
# 30 minutes = 1800 s, publish at an exact time
curl.exe -X POST "http://localhost:8080/api/streams/1/produce-bundle?preview=false&enableTimer=true&publishTime=2026-11-30T20:00"
```

Expected: a new folder under `output/` named
`<title-slug>_2026-11-30_20-00/` containing six files.

## 2. T−12h — verify the bundle

```powershell
$b = "output\<bundle-folder>"
ffprobe -v error -show_entries format=duration,size `
  -show_entries stream=codec_type,codec_name,width,height,r_frame_rate `
  -of default=noprint_wrappers=1 "$b\<video>.mp4"

ffmpeg -hide_banner -nostats -i "$b\<video>.mp4" -af ebur128=peak=true -f null - 2>&1 |
  Select-String "I:|LRA:|Peak:"
```

Check: duration 1800.0, `r_frame_rate=30/1`, `I ≈ -16`, `LRA ≥ 4`, `Peak ≤ -1.0`.

Visual spot-check (must be eyeballed once per new asset, then reused):

```powershell
ffmpeg -y -i "$b\<video>.mp4" -vf "fps=1/60,scale=960:-1,tile=5x2" -frames:v 1 "$b\contact.png"
```

Look for: pen detached from fingers, smeared hand, frozen cat, seam flash.

## 3. T−6h — decide on the animation engine

**If antigravity's 72 s multi-action loop has landed and passes gate 5/6** → use it.

**If not**, the current mesh-warp loop will fail gate 5. Two options:

- **Ship anyway** as a premiere (motion is subtle at 1080p; viewers tolerate it),
  and note the limitation internally.
- **Block** the premiere until the articulated rig lands.

The articulated rig (the permanent fix) is:

1. Slice `base_room.png` into layers: `background`, `torso`, `head`, `upper_arm`,
   `forearm`, `hand_pen`, `page`, `cat`, `foreground`.
2. Inpaint the regions hidden behind each layer (OpenCV Telea or LaMa) so no hole
   appears when a layer moves.
3. Drive with forward kinematics: shoulder → elbow → wrist, plus a pen-tip
   constraint to the notebook line.
4. Reveal ink procedurally along the pen path.
5. Export at 30 fps.

This is the only free path to reference-grade hand motion on 4 GB VRAM.

## 4. T−2h — lock the exact time

```powershell
curl.exe -X POST "http://localhost:8080/api/streams/1/schedule?targetTime=2026-11-30T20:00&mode=PREMIERE"
```

Response must show `resolvedTime == requestedTime` and `exactTimeLock: true`.
If it warns that the time differs → **stop and fix before proceeding**.

## 5. T−30m — broadcast pre-flight

```powershell
curl.exe "http://localhost:8080/api/streams/1/broadcast-readiness"
```

Blockers must be empty. `YOUTUBE_STREAM_KEY` must be set in the environment —
never in git, never in logs.

**Current limitation:** `ExactScheduleExecutionService` does *not* spawn FFmpeg.
Until `FfmpegBroadcastService` exists, the broadcast is manual:

```powershell
ffmpeg -re -stream_loop -1 -i "$b\<video>.mp4" `
  -c:v libx264 -preset veryfast -b:v 4500k -maxrate 4500k -bufsize 9000k `
  -g 60 -keyint_min 60 -sc_threshold 0 `
  -c:a aac -b:a 192k -ar 44100 `
  -f flv "rtmp://a.rtmp.youtube.com/live2/$env:YOUTUBE_STREAM_KEY"
```

`-stream_loop -1` means a 30-minute file can run for hours with no re-render and
no 4 GB intermediate. Use `h264_nvenc` instead of `libx264` once throughput is
measured on the GTX 1650.

## 6. T−0 — start

- Premiere: YouTube starts automatically at the scheduled time; FFmpeg is not needed.
- Live: start the FFmpeg push 10 s before the target, confirm YouTube Studio shows
  "Good" stream health, then let it run.

## 7. Post-premiere

1. Record actual start/end, average bitrate, dropped frames.
2. Move the bundle folder to `output/archive/` if it should not be re-used.
3. Add findings to `docs/PROJECT_STATE.md` §3 (defects) and §5 (next actions).
4. Commit only your own files, message suffixed `[antigravity]` or `[opencode]`.

---

## 8. Fallback ladder

| Failure | Fallback |
|---|---|
| Render fails | previous approved bundle in `output/` |
| Audio fails QA | reuse last QA-passed `*-audio.m4a` |
| Foley missing | mix at 88/12/0 (music/ambience only) |
| Bundle packaging fails | video still exists in `output/`; re-run `produce-bundle` |
| Broadcast pre-flight blocked | publish as scheduled premiere instead of live |
| Exact time differs | **abort**, do not publish at the wrong time |

---

## 9. Division of labour for the next premiere

| Area | antigravity | opencode |
|---|---|---|
| `animate_scene.py`, master loop | ✅ owner | review only |
| `ProceduralLofiEngine`, foley, mix | ✅ owner | verify stem |
| `VideoProductionAgent` | ✅ owner | review only |
| `ProductionPipelineService`, `StreamController` | ✅ owner | review only |
| `VideoBundleService`, bundle contract | review only | ✅ owner |
| QA gates, `run_qa_suite.ps1` | shared | shared |
| Broadcast implementation | — | ✅ owner |
| README, `docs/` | review | ✅ owner |

Never edit a file claimed by the other agent. Check `docs/coordination/CLAIMS.md`.
