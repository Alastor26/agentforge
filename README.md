# AI-Streaming — AgentForge Platform

## Project Overview
An AI-powered streaming ecosystem built on a Java-first multi-agent framework (AgentForge).  
The initial product is an automated YouTube livestream production system.

---

## Environment (Verified)

| Tool | Version | Status |
|------|---------|--------|
| Java (OpenJDK Temurin) | 21.0.10 LTS | ✅ Verified |
| javac | 21.0.10 | ✅ Verified |
| Git | 2.56.1.windows.1 | ✅ Verified |
| Apache Maven | 3.10.2 | ✅ Installed — `C:\Users\hp\tools\apache-maven-3.10.2` |
| FFmpeg | 9.1 (full build) | 🔄 Installing via winget |
| OBS Studio | — | ⏳ Pending (Phase 8) |
| OS | Windows 11 | ✅ |

---

## Workspace Structure

```
AI-Streaming/
├── src/                        Java/Spring Boot source code
│   └── main/
│       ├── java/
│       │   └── com/aistreaming/
│       └── resources/
├── assets/
│   ├── characters/             Character reference images
│   ├── backgrounds/            Background scene images
│   ├── audio/                  Music and ambience tracks
│   └── animations/             Animation segments and frames
├── output/                     Rendered video output
├── logs/                       Application and production logs
├── config/                     Stream and application configuration
├── scripts/                    Utility and automation scripts
├── pom.xml                     Maven build file
├── .gitignore
└── README.md
```

---

## Architecture

### Technology Stack

| Layer | Technology |
|-------|-----------|
| Core language | Java 21+ |
| Framework | Spring Boot |
| AI integration | LangChain4j |
| Database | SQLite (initial) |
| Media processing | FFmpeg |
| Broadcasting | OBS Studio / FFmpeg |
| Agent communication | MCP / structured JSON |

### Agent Architecture (Planned)

```
Supervisor / Orchestrator
├── Planner Agent
├── Creative Director Agent
├── Character & Scene Agent
├── Animation Agent
├── Audio Agent
├── Video Production Agent
├── Quality Assurance Agent
└── Streaming Agent
```

---

## Production Pipeline

```
USER REQUEST → REQUIREMENTS → PLANNING → ASSET PREP
→ ANIMATION + AUDIO → VIDEO ASSEMBLY → QA
→ USER APPROVAL → STREAM CONFIG → BROADCASTING → MONITORING
```

---

## Implementation Progress

| Phase | Description | Status |
|-------|-------------|--------|
| 1 | Inspection & Environment Setup | 🔄 In Progress |
| 2 | Spring Boot Foundation | ⏳ Pending |
| 3 | Agent Orchestration | ⏳ Pending |
| 4 | Stream Configuration System | ⏳ Pending |
| 5 | Asset Preparation | ⏳ Pending |
| 6 | Media Production (FFmpeg) | ⏳ Pending |
| 7 | Quality Assurance | ⏳ Pending |
| 8 | Broadcasting (OBS / FFmpeg) | ⏳ Pending |
| 9 | UI & Management | ⏳ Pending |
| 10 | Testing & Documentation | ⏳ Pending |

---

## Stream Configurations

*(Stream configurations will be recorded here as they are created.)*

---

## Known Issues / Limitations

- FFmpeg installing — media production not yet available
- OBS Studio not yet installed — broadcasting not yet available
- No AI model provider configured yet — agent workflows not yet active

---

## How to Run

*(Instructions will be added once Phase 2 foundation is complete.)*

---

## Git History Conventions

- `feat:` — new feature or capability
- `fix:` — bug fix
- `docs:` — README or documentation update
- `config:` — configuration changes
- `build:` — build system or dependency changes
- `chore:` — maintenance tasks

---

*Last updated: 2026-11-28 | Maintained by AgentForge*
