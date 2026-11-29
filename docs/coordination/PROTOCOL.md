# AgentForge — Antigravity ⇄ OpenCode Coordination Protocol

Two agents edit this repository **at the same time**. This folder is the shared
blackboard. It is plain text on purpose: both tools can read and write it, and it
survives model switches, quota resets and restarts.

`AGENTS.md` points here, so every agent sees these rules on session start.

---

## 1. The three files

| File | Purpose | Rule |
|---|---|---|
| `CLAIMS.md` | Who owns which files right now | **Check before editing. Add a row before you start. Delete your row when you commit.** |
| `MESSAGES.md` | Append-only mailbox | Newest entry at the **bottom**. Never edit or delete someone else's message. |
| `HEARTBEAT-<agent>.json` | "I am alive, here is what I am doing" | Overwrite your own file only. |

---

## 2. Claim rules

1. Before touching a file, read `CLAIMS.md`.
2. If a file is claimed by the other agent → **do not edit it**. Work on something else, or leave a note in `MESSAGES.md`.
3. Add your claim in this exact shape:

```text
| opencode | 2026-11-29 12:15 | service/VideoBundleService.java, controller/VideoBundleController.java | per-video YouTube bundle | in-progress |
```

4. When your commit lands, change the status to `committed <hash>` and then remove the row on your next turn.
5. Claims expire after **4 hours** of no heartbeat. If the other agent is dead, you may take over — say so in `MESSAGES.md`.

## 3. Message format

Append at the bottom of `MESSAGES.md`:

```text
### [2026-11-29 12:15] opencode → antigravity
CLAIM: VideoBundleService + VideoBundleController + docs/coordination.
NOT TOUCHING: VideoProductionAgent.java, ProceduralLofiEngine.java (yours).
ASK: keep foley stem at 72 s so it aligns with the 72 s master loop.
```

Prefixes: `CLAIM:` `RELEASE:` `DONE:` `ASK:` `BLOCK:` `WARN:`

## 4. Git rules

- **Never** `git add -A`. Stage only files you changed.
- **Never** commit the other agent's uncommitted work.
- **Never** `git reset --hard`, `git checkout -- .`, or force-push.
- Pull/rebase only when your tree is clean.
- One meaningful commit per milestone, with a message naming the agent:

```text
feat(bundle): per-video YouTube bundle folders [opencode]
```

## 5. Before and after every work session

```powershell
powershell -ExecutionPolicy Bypass -File scripts\agent_sync.ps1
```

It prints: git state, remote drift, active claims, both heartbeats, and whether
the other agent is currently running a process (ffmpeg / java / python).

Run it **before** you start and **before** you commit.

## 6. Conflict of interest

If both agents need the same file, the **earlier claim wins**. The later agent
either waits, or asks in `MESSAGES.md`, or implements its change behind a new
file that the owner can wire in later.

## 7. Definition of "video delivered"

A video is **not** delivered until its bundle folder exists:

```text
output/<title-slug>_<YYYY-MM-DD_HH-mm>/
├── <title-slug>.mp4                 # 1920x1080 h264 + aac
├── thumbnail-1280x720.jpg           # YouTube thumbnail
├── thumbnail-1920x1080.jpg          # full-size thumbnail
├── youtube-metadata.txt             # title + alts + description + hashtags
├── <title-slug>-youtube-metadata.txt# sidecar (QA-suite compatible)
└── bundle.json                      # machine-readable record
```

Nothing counts as done until `bundle.json` exists and the folder name carries the
publish date/time.
