# AI-Streaming — AgentForge Platform

## Project Overview
**AgentForge** is an AI-powered streaming ecosystem built on a Java-first multi-agent architecture.
The initial implementation is an automated YouTube 24/7 and scheduled study livestream platform for the brand **Home Boy** (inspired by the Lofi Girl aesthetic), designed to plan, generate, assemble, validate, and broadcast cozy, focus-enhancing anime study sessions.

- **YouTube Channel**: [Home Boy (UC_dO3Gm0xf5nHG3-3KD_yfQ)](https://www.youtube.com/channel/UC_dO3Gm0xf5nHG3-3KD_yfQ)
- **GitHub Repository**: [https://github.com/Alastor26/agentforge](https://github.com/Alastor26/agentforge)
- **Current Core Character**: "Home Boy" (male student in cozy navy sweatshirt, over-ear headphones, studying at desk)

---

## Environment (Verified)

| Tool | Version | Status | Location / Details |
|------|---------|--------|---------------------|
| Java (OpenJDK Temurin) | 21.0.10 LTS | ✅ Verified | On system PATH |
| Java Compiler (javac) | 21.0.10 | ✅ Verified | On system PATH |
| Git | 2.56.1.windows.1 | ✅ Verified | Configured with remote `origin` |
| Apache Maven | 3.10.2 | ✅ Installed & Verified | `C:\Users\hp\tools\apache-maven-3.10.2\bin` (User PATH) |
| FFmpeg | 9.1-full_build | ✅ Installed & Verified | `Gyan.FFmpeg` via WinGet (User PATH) |
| SQLite | 3.47.1 | ✅ Verified | Embedded runtime database (`config/agentforge.db`) |
| OBS Studio | — | ⏳ Phase 8 | Planned for broadcasting integration |
| Operating System | Windows 11 (amd64) | ✅ Verified | HP Victus 15 (i5-12450H, GTX 1650 4GB VRAM) |

---

## Workspace Structure

```text
AI-Streaming/
├── src/
│   ├── main/
│   │   ├── java/com/aistreaming/agentforge/
│   │   │   ├── AgentForgeApplication.java           # Spring Boot entry point & startup diagnostics
│   │   │   ├── agent/
│   │   │   │   ├── Agent.java                       # Base interface for all agents
│   │   │   │   ├── PlannerAgent.java                # Requirement validation & production planning
│   │   │   │   ├── CreativeDirectorAgent.java       # Visual continuity, brief builder & overlay specs
│   │   │   │   └── ProductionPlan.java              # Structured production plan record
│   │   │   ├── config/
│   │   │   │   ├── AgentForgeProperties.java        # Type-safe @ConfigurationProperties
│   │   │   │   └── SeedDataInitializer.java         # Auto-seeds 5 scenes, character, & default stream
│   │   │   ├── controller/
│   │   │   │   ├── HealthController.java            # /api/health (DB counts, FFmpeg toolchain status)
│   │   │   │   └── StreamController.java            # /api/streams, /api/scenes, /api/audio, etc.
│   │   │   ├── model/
│   │   │   │   ├── StreamSession.java               # Stream configuration & lifecycle entity
│   │   │   │   ├── PipelineStage.java               # Stage-by-stage status & failure recovery
│   │   │   │   ├── SceneProfile.java                # Time-aware scene configurations & palettes
│   │   │   │   ├── AudioTrack.java                  # Reusable music/ambience tracks & license gates
│   │   │   │   └── StreamCharacter.java             # Reusable character pool (public & members-only)
│   │   │   ├── pipeline/
│   │   │   │   ├── ProductionSupervisor.java        # Orchestrator & retry/resume manager
│   │   │   │   └── ProductionPipelineService.java   # 10-stage lifecycle service & planning handoff
│   │   │   ├── repository/                          # Spring Data JPA repositories
│   │   │   │   ├── StreamSessionRepository.java
│   │   │   │   ├── PipelineStageRepository.java
│   │   │   │   ├── SceneProfileRepository.java
│   │   │   │   ├── AudioTrackRepository.java
│   │   │   │   └── StreamCharacterRepository.java
│   │   │   └── service/
│   │   │       ├── TimeAwareSceneSelector.java      # Dynamic scene selection by time & season
│   │   │       ├── StreamTitleGenerator.java        # Clickbait study titles & trending SEO hashtags
│   │   │       ├── StreamScheduler.java             # Peak study traffic analysis & schedule nudging
│   │   │       ├── AudioLibraryService.java         # YouTube-safe license gates & favourite scoring
│   │   │       └── MediaToolHealthService.java      # FFmpeg/FFprobe process health checker
│   │   └── resources/
│   │       └── application.properties               # Database, logging, and AgentForge config
│   └── test/
│       └── java/com/aistreaming/agentforge/
│           ├── AgentForgeApplicationTests.java      # Application context verification
│           ├── pipeline/ProductionPipelineIntegrationTest.java # End-to-end pipeline & seeding test
│           └── service/
│               ├── TimeAwareSceneSelectorTest.java  # Day/Night/Season time-aware test cases
│               ├── StreamTitleAndSchedulerTest.java # Clickbait SEO & scheduling peak tests
│               └── AudioLibraryServiceTest.java     # YouTube license safety & retention tests
├── assets/
│   ├── characters/
│   │   ├── reference_main_character.jpg             # User reference image for Home Boy
│   │   ├── homeboy_channel_logo.jpg                 # Generated 2D anime YouTube channel profile icon
│   │   ├── homeboy_channel_banner.jpg               # Generated YouTube channel header banner
│   │   └── homeboy_watermark.png                    # Generated video corner watermark badge
│   ├── backgrounds/                                 # Scene background assets per time profile
│   ├── audio/                                       # Reusable lofi beats & ambience tracks
│   └── animations/                                  # 15-second loop segments & sprite sequences
├── config/
│   ├── stream-study-session-01.yml                  # Comprehensive YAML stream profile
│   └── agentforge.db                                # SQLite runtime database
├── output/                                          # Rendered media segments & final video
├── logs/                                            # Application & production log output
├── scripts/                                         # FFmpeg rendering & automation scripts
├── pom.xml                                          # Maven build configuration
├── .gitattributes                                   # LF line-ending normalization
├── .gitignore                                       # Secret, build, and media exclusions
└── README.md                                        # Master project tracker & handoff doc
```

---

## Architecture & Design Principles

### 1. Technology Stack
- **Language**: Java 21 LTS (Eclipse Temurin)
- **Framework**: Spring Boot 3.4.1 (Web, Data JPA, Lombok)
- **Persistence**: SQLite with Hibernate Community Dialect
- **Media Engine**: FFmpeg 9.1 (Gyan full build)
- **AI / Multi-Agent**: LangChain4j & provider-neutral orchestrator
- **Communication Protocol**: Structured JSON / REST API / Agent handoffs

### 2. Time-Aware Scene System
Streams dynamically adapt their visual and audio environment to match real-world local time and season, preventing jarring contradictions (e.g., viewers studying on a bright spring afternoon will not see a rainy midnight scene):

| Time Window | Season | Scene Profile | Mood & Aesthetic | Audio & Ambience |
|-------------|--------|---------------|------------------|------------------|
| 20:00 – 06:00 | Any | `night-rain` | Rainy night, warm amber lamp, wet window | Rain on glass, soft city, warm lofi |
| 06:00 – 11:00 | Spring/Summer | `day-spring-morning` | Soft golden sunlight, cherry blossom petals | Birds chirping, gentle breeze, energetic lofi |
| 11:00 – 17:00 | Spring/Autumn | `day-spring` | Bright daylight, cherry blossoms outside | Wind, distant nature, light focus lofi |
| 11:00 – 17:00 | Summer | `day-summer-bright` | High sunshine, lush green window view | Summer breeze, cicadas, upbeat lofi |
| 17:00 – 20:00 | Any | `evening-golden-hour` | Warm orange/dusk sunset, city silhouette | Distant evening city, determined lofi |

### 3. Reusable YouTube-Safe Audio Library
- **Permanent Track Storage**: Audio tracks are cataloged in SQLite with license metadata, genre, mood, and compatible scene tags.
- **Copyright & Monetization Gate**: Tracks with `UNKNOWN` or `CREATIVE_COMMONS_BY_NC` licenses are strictly prohibited from streams.
- **Audience Retention & Favorites**: High-retention tracks are scored and flagged as favorites, prioritizing them for future stream re-use.

### 4. Clickbait SEO & Peak Scheduling
- **Title Generator**: Scene-tailored emotional hooks with duration markers and emojis (e.g., `"you WON'T FALL ASLEEP studying to this 🎧 | 2-Hour lofi night session"`).
- **Hashtags**: Automated ranking of high-volume keywords (`#lofi`, `#studymusic`, `#deepfocus`) combined with scene tags (`#lofirain`, `#cherryblossomlofi`).
- **Peak Schedule Engine**: Identifies prime study traffic windows (Sunday–Wednesday 17:00–22:00 IST, Saturday morning 10:00 IST) and automatically nudges streams away from social drop-off days (Thursday & Friday nights).

### 5. Multi-Character & Members-Only Roadmap
The `StreamCharacter` entity supports individual or group study sessions. A planned expansion introduces **Members-Only Group Study Streams** featuring a collaborative study room with multiple male and female anime characters studying together.

---

## Production Pipeline Status

```text
[1] REQUIREMENTS (Completed)
        ↓
[2] PLANNING (Completed)
        ↓
[3] ASSET PREPARATION (Active - Brand & Art Built)
        ↓
[4] ANIMATION & AUDIO (Ready for loop assembly)
        ↓
[5] VIDEO ASSEMBLY (FFmpeg Pre-rendered Loop + Timer)
        ↓
[6] QUALITY ASSURANCE (Duration, FPS, Audio Check)
        ↓
[7] USER APPROVAL (Mandatory explicit sign-off)
        ↓
[8] STREAM CONFIG & BROADCASTING (OBS / RTMP)
        ↓
[9] MONITORING & RECOVERY (Supervisor loop)
```

---

## Implementation Progress

| Phase | Description | Status | Commit / Notes |
|-------|-------------|--------|----------------|
| 1 | Project Inspection & Environment Setup | ✅ Complete | Commit `63f96cd` (Java 21, Maven 3.10.2, FFmpeg 9.1 verified) |
| 2 | Foundation & Persistence | ✅ Complete | Commit `63f96cd` & `f254a9e` (Spring Boot, JPA, SQLite) |
| 3 | Agent Orchestration & Services | ✅ Complete | Commit `f254a9e` (Supervisor, Planner, Creative Director, Scheduler) |
| 4 | Stream Configuration & Brand Setup | ✅ Complete | Configured for channel "Home Boy", time-aware scenes, clickbait SEO |
| 5 | Asset Preparation | 🔄 In Progress | Logo, banner, watermark created; character & audio assets in progress |
| 6 | Media Production (FFmpeg) | ⏳ Next | 15s seamless loop + elapsed timer overlay + audio mix pipeline |
| 7 | Quality Assurance | ⏳ Pending | Automated media duration, resolution, audio level validation |
| 8 | Broadcasting (OBS / FFmpeg) | ⏳ Pending | YouTube RTMP broadcast controls & stream health monitoring |
| 9 | UI & Management | ⏳ Pending | REST endpoints active; web dashboard to follow |
| 10 | Testing & Documentation | ✅ Active | 12 automated unit/integration tests passing cleanly |

---

## How to Build, Test, and Run

### Run Automated Tests
```powershell
$env:PATH += ";C:\Users\hp\tools\apache-maven-3.10.2\bin"
cd "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"
mvn test
```
*Current test suite: 12 tests running against in-memory SQLite, verifying application context, pipeline transitions, time classification, SEO titles, scheduling nudges, and audio monetization filtering.*

### Run Spring Boot Application
```powershell
$env:PATH += ";C:\Users\hp\tools\apache-maven-3.10.2\bin"
cd "C:\AI Models Idea\Antigravity_Workspace\AI-Streaming"
mvn spring-boot:run
```
Once started, the following REST endpoints are available:
- `GET http://localhost:8080/api/health` — Platform status, database entity counts, FFmpeg toolchain verification.
- `GET http://localhost:8080/api/streams` — List active stream configurations.
- `GET http://localhost:8080/api/streams/preview-now?durationMinutes=120` — Real-time scene, title, hashtags, and schedule evaluation for the current instant.
- `GET http://localhost:8080/api/scenes` — All 5 time-aware scene profiles.
- `GET http://localhost:8080/api/characters` — Configured characters (`Home Boy` etc.).
- `GET http://localhost:8080/api/audio` — Catalog of YouTube-safe audio tracks.

---

## Git Conventions & Commit History

- `63f96cd` — `build: Phase 1 foundation — Spring Boot scaffold, Maven 3.10.2, FFmpeg 9.1 verified`
- `1fc19e9` — `feat: time-aware scene system + title/hashtag generator + stream config`
- `f254a9e` — `feat: Phase 2/3 persistence, agent planning, audio library, and REST API`

---

*Last updated: 2026-11-29 | Maintained by AgentForge Engineering Team*
