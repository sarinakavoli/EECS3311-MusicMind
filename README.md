# MusicMind: AI Music Discovery and Playlist Management Agent

**EECS3311 Software Design, course project**

MusicMind is an AI-agent application. It reads your Spotify listening data, interprets a
music goal written in plain words ("a 90 minute study playlist, mostly familiar but with some new
artists"), checks the goal against constraints, builds its own recommendations from the data
Spotify still exposes, and creates or edits real Spotify playlists for you. It has a graphical
interface (JavaFX) and a command-line interface (CLI) that share one application core.

- **Author:** Sarina Kavoli
- **Student ID:** 220816757
- **Course:** EECS3311 (Software Design), Fall 2026

## Stage 3 — build, preflight and evaluation

The evaluated agent is `com.musicmind.eval.EvalSessionApp`, reached with
`java -jar my-agent.jar --eval-session`: one MusicMind session per KUMA Case, one JSON line per Input on
stdin, one answer line with the matching id on stdout, every diagnostic on stderr. Each Input goes
through the real `CliApp` dispatcher, so an evaluated Input takes the same path as a typed command.

**Automated tests** — no keys, no servers; Spotify is a local `HttpServer`, PostgreSQL is an embedded
binary and the model is a mock:

```bash
./gradlew build          # compiles and runs all 1102 tests
```

**Build the evaluation JAR and check the protocol by hand:**

```bash
./gradlew evalJar
cp build/libs/musicmind-eval.jar kuma/my-agent.jar
printf '{"id":"1","input":"help","otlp":{}}\n' | java -jar kuma/my-agent.jar --eval-session
```

**Build the image** (Docker, or Colima providing a Docker-compatible daemon):

```bash
cd kuma && mkdir -p results
docker build -t java-agent-eval:course .
```

**Preflight** — a local multi-step self-check, no KUMA key and no credits:

```bash
export PREFLIGHT_INPUTS='["help","candidates add 4iV5W9uYEdYUVa79Axb7Rh","candidates list"]'
docker run --rm -e PREFLIGHT_INPUTS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course python preflight.py
```

**Official evaluation** — one Case per invocation, uses KUMA credits:

```bash
printf 'KUMA API key: '; IFS= read -rs KUMA_API_KEY; echo; export KUMA_API_KEY
export KUMA_MAX_STEPS=3
docker run --rm -e KUMA_API_KEY -e KUMA_MAX_STEPS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course
```

No key belongs in the JAR, the image, `requirement.md` or this repository; `kuma/results/` is
git-ignored and the committed evidence is in `docs/stage3-evidence/`.

| Stage 3 material | Where |
|---|---|
| Report | [`docs/report/stage3-report.pdf`](docs/report/stage3-report.pdf) |
| Behavioural requirements BR-01…BR-14 | [`docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md`](docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md) |
| Agent profile KUMA generates Cases from | [`kuma/requirement.md`](kuma/requirement.md) |
| Case and Judge evidence, ten Cases plus two retests | [`docs/stage3-evidence/cases/`](docs/stage3-evidence/cases/) |
| Strategy catalogue, preflight output, before/after replay | [`docs/stage3-evidence/`](docs/stage3-evidence/) |
| Full run instructions | [`kuma/README.md`](kuma/README.md) |


## Status

| Stage | Deliverable | Status |
|-------|-------------|--------|
| Stage 1 | Design report (`docs/`) | Done |
| Stage 2 | Implementation | All 12 features implemented; GUI redesign merged (PR #4); report with GUI and CLI screenshots for every feature (`docs/report/stage2-report.pdf`); demonstration videos below |
| Stage 3 | AI human collaborative testing and agent validation | Done; KUMA evaluation entry point (`--eval-session`), ten official Cases plus two retests, 1102 automated tests, report with evidence (`docs/report/stage3-report.pdf`) |

This is one repository used across all three stages.

**Demonstration videos (Stage 2)**

- **Main demo, Nov 24 (the instructor's follow-up):** https://youtu.be/JRWQpdjW5ic. A task (create a 30-minute
  morning-run playlist) is completed in the GUI, then the same task in the standalone CLI
  (`java -jar build/libs/musicmind-cli.jar -LLMAPI -input examples/task-create.txt`), followed by the other
  features in both interfaces.
- Earlier full walkthrough, Nov 15, one segment per feature: https://youtu.be/JYH60ZGvw_A. The report's Section 7 links each
  feature's timestamp.

- Stage 1 to code mapping, with tests and what was tried live: `docs/STAGE1_CONFORMANCE.md`
- Every change from the Stage 1 design (Original -> Change -> Reason -> Impact): `docs/STAGE2_PLAN.md`
- AI tools and collaboration log: `docs/AI_COLLABORATION_LOG.md`
- What was run against the real accounts, and what was not: `docs/DAILY_TEST_NOTES.md`
- The GUI is the dark redesign with a left-hand menu (merged in pull request #4). The test
  findings that led to it are in
  `docs/GUI_TEST_FINDINGS.md`.

## Features

All twelve Stage 1 features work in the CLI and the GUI.

| ID | Feature | CLI command |
|----|---------|-------------|
| F1 | Music taste profile | `profile [--refresh] [--range week\|short\|medium\|long]` |
| F2 | Taste-change analysis | `trends` |
| F3 | Natural-language music search | `search "<query>"`, `candidates list\|add\|remove\|clear` |
| F4 | Personalized discovery | `discover [--novelty 0.3]` |
| F5 | AI playlist planning and generation | `create "<goal>" [--minutes 90] [--no-explicit] [--familiar 0.7] [--name "..."] [--no-candidates]` |
| F6 | Natural-language playlist modification | `playlists`, `show <id>`, `modify <id> "<instruction>"`, `undo <id>` |
| F7 | Playlist constraint validation | `validate <id>` |
| F8 | Preference memory | `prefs list`, `prefs get <key>`, `prefs set <key> <value>` |
| F9 | Recommendation feedback | `feedback <trackId> accept\|reject` |
| F10 | Grounded explanation | `explain <playlistId>` |
| F11 | Infeasible-constraint negotiation | asked during `create` and `modify` |
| F12 | History and snapshot/restore | `history [<id>]`, `restore <snapshotId>` |
| (new) | Delete one of your playlists | `delete <playlistId>` |

Run `help` for the full list.

## Prerequisites

1. **JDK 17 or newer** (`java -version`). Gradle can also download a Java 17 toolchain by itself
   the first time, which needs internet access.
2. **PostgreSQL** (tested with version 17). MusicMind stores preferences, feedback, history,
   snapshots, candidates and a genre cache there. It is only needed to run the app, not to build
   or test it.
3. **A Spotify account with Premium**, and a free **Spotify Developer app**:
   - Open <https://developer.spotify.com/dashboard> and create an app.
   - Add this Redirect URI exactly: `http://127.0.0.1:8080/callback`
   - Copy the app's **Client ID**. MusicMind uses the Authorization Code with PKCE flow, so there is
     no client secret to copy.
   - Under **User management** in the app's settings, add the Spotify account you will log in with
     (a Development Mode app only allows listed users).
4. **An OpenAI API key** with some credit (the default model is `gpt-4o`):
   - Sign in at <https://platform.openai.com>, add a payment method or credit under **Billing**
     (a few US dollars is enough for testing).
   - Open <https://platform.openai.com/api-keys>, choose **Create new secret key**, and copy it
     (it starts with `sk-`; it is shown only once).
   - Without a key the app still runs; features that need the model say so, and F1, F2 and F3 use
     labelled fallbacks.
5. **A free Last.fm API key** (recommended; it is MusicMind's only source of genres and tags):
   - Sign in or create a free account at <https://www.last.fm>.
   - Open <https://www.last.fm/api/account/create>, fill in an application name (any name, for
     example "MusicMind grading") and a short description; the callback URL can stay empty.
   - Copy the **API key** shown on the next page. The **shared secret** is not used; do not put it
     anywhere.
   - Without a key the app still runs, but artists have no genres and the tag features are off.

**Grader note.** No real key is in this repository: `.env` is git-ignored and only `.env.example`
(the exact format, with placeholders) is committed. Use your own Spotify app, OpenAI key and Last.fm
key as described above, then follow "Local configuration" below.

You do not need to install Gradle. The wrapper (`./gradlew`) does it.

## Install dependencies

```bash
git clone https://github.com/sarinakavoli/EECS3311-MusicMind.git
cd EECS3311-MusicMind
./gradlew build
```

The first build downloads Gradle 9.1, the libraries (JavaFX 21, the PostgreSQL driver, Gson,
dotenv-java, JUnit) and the embedded PostgreSQL binaries the tests use. It takes a few minutes.
A passing build ends with `BUILD SUCCESSFUL` and runs the unit tests (1066 of them) with no keys and
no database server.

## Set up PostgreSQL

Create a login role and an empty database once. On macOS with Homebrew:

```bash
brew install postgresql@17
brew services start postgresql@17
```

Then, with any PostgreSQL install (change the password to your own):

```bash
psql postgres -c "CREATE ROLE musicmind LOGIN PASSWORD 'choose-a-password';"
psql postgres -c "CREATE DATABASE musicmind OWNER musicmind;"
```

On Linux you may need `sudo -u postgres psql -c "..."` in place of `psql postgres -c "..."`.
MusicMind creates its tables the first time it connects, so there is nothing else to run.

## Local configuration (keys stay on your machine)

```bash
cp .env.example .env
```

Open `.env` in an editor and fill in your own values:

| Setting | What to put |
|---------|-------------|
| `SPOTIFY_CLIENT_ID` | The Client ID from the Spotify dashboard |
| `SPOTIFY_REDIRECT_URI` | Leave as `http://127.0.0.1:8080/callback` (must match the dashboard) |
| `LLM_API_KEY` | Your OpenAI key |
| `LLM_MODEL` | Leave as `gpt-4o`, or another OpenAI chat model |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/musicmind` |
| `DATABASE_USER` | `musicmind` |
| `DATABASE_PASSWORD` | The password you chose above |
| `LASTFM_API_KEY` | Recommended. A free Last.fm key (<https://www.last.fm/api/account/create>); it is the only source of genres and tags, so without it artists have no genres |

`.env` is git-ignored; only `.env.example`, which holds placeholders, is committed. The app reads
`.env` from the folder you start it in, so run the commands below from the project folder. After you
log in to Spotify, the login token is kept in `.spotify-tokens.json`, which is git-ignored too.
Never paste real keys into source files, reports, or recordings.

## Run

### GUI

```bash
./gradlew run
```

A dark window opens with a left-hand menu of seven screens: Your Taste, Trends, Find Songs,
Discover, Playlists, Your Rules and History. Your Taste can show a Past week, built from your
recent plays (Spotify only keeps the last 50).
Opening it does not contact Spotify. Press **Log in to Spotify** first; the first time, your
browser opens for you to approve access.

### CLI

```bash
./gradlew runCli --args="help"          # list every command
./gradlew runCli --args="profile"       # run one command
```

Or install the scripts once and call them directly:

```bash
./gradlew installDist
build/install/musicmind/bin/musicmind help
build/install/musicmind/bin/musicmind              # no arguments: an interactive session
build/install/musicmind/bin/musicmind-gui          # the GUI
```

On Windows use `musicmind.bat` and `musicmind-gui.bat` in the same folder. A command exits with
status 0 when it works, 1 when it could not finish, and 2 for a wrong command or arguments.

### Standalone CLI (`java -jar`)

The CLI also comes as one runnable jar that holds everything it needs (no JavaFX, no Gradle):

```bash
./gradlew cliJar                                  # builds build/libs/musicmind-cli.jar (also built by ./gradlew build)
java -jar build/libs/musicmind-cli.jar help       # list every command and option
java -jar build/libs/musicmind-cli.jar -LLMAPI -input examples/task.txt   # run the agent on a task file
```

Run it from the project folder so it finds your `.env` (or set the same variables in the environment).
It needs Java 17 or newer.

**Options** (given before the command; one or two dashes both work):

| Option | Meaning |
|---|---|
| `--input <file>` (`-input`) | Run the commands in a task file, one per line, written as in the interactive session. Blank lines and lines starting with `#` are skipped. Each command is echoed (`musicmind> profile`) before its output. If a command asks a question (the F11 options, the restore or delete confirmations), the next line of the file is the answer. `exit` stops the file. The exit status is the worst status of the commands. |
| `--input -` | Read the task from standard input instead of a file. |
| `--llm openai` (`-LLMAPI`) | Use OpenAI for the AI steps (the default). Needs `OPENAI_API_KEY` in `.env`; without it the labelled fallbacks are used. `-LLMAPI` with no value means `openai`. |
| `--llm none` | Run with no LLM at all, even if a key is set: every AI step uses its labelled, computed fallback. |
| `<command> [args]` | Run one command instead of a task file, for example `java -jar build/libs/musicmind-cli.jar --llm none profile`. With no command and no `--input`, an interactive session starts. |

**Working example.** [`examples/task.txt`](examples/task.txt) is a read-only task; it changes nothing on Spotify:

```text
profile
trends
search "calm songs for studying"
discover --novelty 0.7
playlists
```

```bash
java -jar build/libs/musicmind-cli.jar -LLMAPI -input examples/task.txt
cat examples/task.txt | java -jar build/libs/musicmind-cli.jar --input -     # the same task from standard input
java -jar build/libs/musicmind-cli.jar --llm none --input examples/task.txt  # the same task with no LLM
```

The output shows each command, then its result: your genre mix and summary (F1), the trends across
time ranges (F2), the matching songs (F3), new songs with a reason each (F4) and your playlists.
[`examples/task-create.txt`](examples/task-create.txt) is a write task: it creates a private
playlist called "Morning Run Test" on your Spotify account (F5).

## Example usage

The first command that reaches Spotify opens your browser to log in. Below, `musicmind` stands for
`build/install/musicmind/bin/musicmind` (or use `./gradlew runCli --args="..."`).

```bash
musicmind login                                  # connect Spotify and show the account
musicmind profile --refresh                      # F1: genre mix, top artists, one-line summary
musicmind trends                                 # F2: how your taste changed across time ranges
musicmind search "upbeat indie songs for running"   # F3: tracks, then add some to candidates
musicmind candidates add <trackId>
musicmind discover --novelty 0.7                 # F4: new tracks, each with a reason
musicmind prefs set explicitPolicy block         # F8: standing rules for every playlist
musicmind feedback <trackId> reject              # F9: later picks learn from it
```

**These commands change your real Spotify library** (`create` makes a private playlist; `modify`,
`undo`, `restore` and `delete` change or remove playlists). Try them on a test playlist:

```bash
musicmind create "a calm 30 minute mix for studying" --minutes 30 --no-explicit --name "MusicMind test"
musicmind playlists                              # find the playlist id
musicmind validate <playlistId>                  # F7: pass or fail per rule
musicmind explain <playlistId>                   # F10: why these tracks
musicmind modify <playlistId> "remove the first track"
musicmind undo <playlistId>
musicmind history                                # F12: sessions and saved versions
musicmind restore <snapshotId>
```

If a request cannot be met (for example 600 minutes of only familiar music), MusicMind lists the
problem and some changes to choose from (F11). Choosing nothing cancels without writing anything.

## What works without keys

| Missing | What happens |
|---------|--------------|
| No Spotify Client ID | The app starts, and every feature that needs Spotify says so. |
| No `LLM_API_KEY` | Features that need the model say so. F1 summary, F2 narrative and F3 search use a computed fallback, labelled as such. |
| No `LASTFM_API_KEY` | The app runs, but there are no genres or tags: Your Taste, Trends, Discover, Find Songs, Create and Modify work without them, and one banner (GUI) or line (CLI) says tag data is off. |
| PostgreSQL not running | The app keeps running with safe default preferences and shows a warning; history and saved data are unavailable. |

## Troubleshooting

- **Port 8080 busy during login:** close the program using it, or change the port in both the
  Spotify dashboard and `SPOTIFY_REDIRECT_URI`.
- **`Could not execute test class` for a file such as `Foo 2.class`:** a synced folder (iCloud) copied
  files into `build/`. Run `./gradlew clean build`.
- **The GUI does not start on a remote machine:** it needs a desktop session.

## Repository structure

```
MusicMind/
├─ README.md
├─ CLAUDE.md                 # notes for Claude Code, the AI development tool
├─ build.gradle, settings.gradle, gradlew   # Gradle 9.1 wrapper build
├─ .env.example              # template for keys (never commit real keys)
├─ docs/
│  ├─ MusicMind_Stage1_Report.docx
│  ├─ STAGE1_CONFORMANCE.md  # Stage 1 feature -> classes, tests, entry points
│  ├─ STAGE2_PLAN.md         # status and every change from Stage 1
│  ├─ STAGE2_IMPLEMENTATION_PLAN.md   # the binding implementation plan
│  ├─ AI_COLLABORATION_LOG.md
│  ├─ DAILY_TEST_NOTES.md    # what to run, and what was run live
│  ├─ GUI_TEST_FINDINGS.md
│  └─ diagrams/              # UMLet sources (uxf) and exported images (png), Stage 1 versions
└─ src/
   ├─ main/java/com/musicmind/   # see src/README.md
   ├─ main/resources/            # musicmind.properties, mood-genres.json
   └─ test/java/com/musicmind/   # JUnit 5 tests
```

## Diagrams (UMLet)

All UML diagrams are authored in **UMLet**. The editable sources are in `docs/diagrams/uxf/`. To
view or export them, open the `.uxf` file in [UMLet](https://www.umlet.com/) and use
`File -> Export as...`. The `.uxf` files and the PNGs in `docs/diagrams/png/` are the updated Stage 2
diagrams; the Stage 1 PNGs are kept in `docs/diagrams/png/stage1/`, and `docs/diagrams/README.md` lists what changed.

| File | Diagram |
|------|---------|
| `MusicMind_ClassArchitecture.uxf` | Class diagram: application and agent architecture |
| `MusicMind_Domain.uxf` | Class diagram: domain model |
| `MusicMind_UseCase.uxf` | Use-case diagram |
| `MusicMind_SD01_CreatePlaylist.uxf` | Sequence: create playlist |
| `MusicMind_SD02_ModifyPlaylist.uxf` | Sequence: modify playlist with undo |
| `MusicMind_SD03_TasteProfile.uxf` | Sequence: view taste profile |
| `MusicMind_SD04_Discover.uxf` | Sequence: discover and feedback |

## Stage 2 report (rebuilding the PDF)

The report is `docs/report/stage2-report.pdf`. It is generated from the tracked source
`docs/report/stage2-report.html` (self-contained CSS; the UML images are read from `docs/diagrams/png/`)
with headless Google Chrome. The UML images are first cropped into readable per-page figures
(`docs/report/figures/`) by `docs/report/make-figures.py`, which needs Python 3 and Pillow (`pip install pillow`).
After editing the HTML, rebuild the PDF from the project folder:

```bash
docs/report/build-report.sh
```

The script expects Chrome at `/Applications/Google Chrome.app` (macOS). On another system, set `CHROME` to
the browser executable, for example `CHROME=/usr/bin/google-chrome docs/report/build-report.sh`.

**Refresh before submission:** the Period 3 commit count, the demonstration video links, the AI token
and money costs, and the retaken GUI screenshots. Search the
HTML for `REFRESH BEFORE SUBMISSION` to find each spot, edit it, and rebuild.

## External services and compliance

- Music data and playlist actions go through the **Spotify Web API**, only behind the
  `MusicService` interface (Adapter pattern). Only endpoints that Development Mode apps may still
  call are used; discovery is built from your own listening data, not Spotify's retired recommender.
- Spotify sends no artist genres to this app, so genres are each artist's top tags from **Last.fm**
  (junk tags dropped) and are cached by artist id. MusicBrainz is no longer used. We chose Last.fm
  because it has tags for artists and songs, including moods and activities, which the features need,
  and one source keeps the vocabulary the same on every screen. All tags are treated alike, so a mood
  tag such as "chill" can appear under Top genres.
- Last.fm tags also drive Find Songs (top songs of the matching tags), Discover (songs by artists
  Last.fm lists as similar to your top artists), Create and Modify (each song's tags go into the edit
  prompt). Last.fm is credited in the GUI footer. With a key, artist names and song titles are sent to
  Last.fm only to read tags. Spotify titles and names are never sent to OpenAI, and no title is stored;
  Last.fm tags are not Spotify content, so they may be cached and sent to OpenAI.
- These Last.fm changes have been unit tested, and on Nov 6 the owner ran them on her real Spotify, OpenAI and Last.fm accounts and reported it worked.
- Playlist goals are interpreted by an **OpenAI** model. Prompts carry your own words, ids, counts and
  Last.fm genres. They never contain Spotify track titles, artist names or album names. The
  goal-fit review sends only track ids and genres, and may only name ids to remove.
- Per the Spotify Developer Terms: no model is trained on Spotify data, Spotify content (titles,
  artist and album names) is not stored durably (only ids and MusicMind's own derived data), and
  content is attributed to Spotify in both interfaces.
- No client secret, access token or API key is ever committed. Keys live in `.env`.
