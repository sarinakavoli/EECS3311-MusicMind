# Stage 3: Plan, Status and Changes

**Window:** Dec 1 to Dec 15, 2026. **Due:** Dec 15, 2026. **Last updated:** Dec 6, 2026.

Stage 3 is AI human collaborative testing and agent validation: MusicMind is prepared for local
evaluation, KUMA generates and judges ten Cases against it, each Case is reviewed individually, and the
findings are acted on. The course instructions are `Stage3-Instruction.pdf` and the KUMA student guide;
the working directory for the evaluation is `kuma/`, whose README holds the build, preflight and
evaluation commands.

Changes are recorded the same way as in Stage 2: **Original -> Change -> Reason -> Impact**.

## Status on Dec 6

- The evaluation entry point exists and is tested: `java -jar my-agent.jar --eval-session` speaks the
  course's JSON-line protocol over one MusicMind session per Case. `./gradlew build` passes with
  1087 tests (1066 from Stage 2 plus 21 for the entry point) and needs no keys or database server.
- `kuma/` holds the course-supplied runners unchanged, MusicMind's own `requirement.md`, and a README.
  The fourteen behavioural requirements the Case analyses refer to are in
  `docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md`.
- Not done yet: the Strategy Group coordinate still has to be confirmed against
  `kuma strategies list`; Docker is not installed on the working machine; no preflight run and no
  official Case have been run; the ten Case analyses, the retests and `stage3-report` are outstanding.

## 1. The evaluation entry point

**Original.** MusicMind had two front ends, both interactive: `com.musicmind.cli.CliApp` (a typed
command or an interactive session) and the JavaFX GUI. Neither can be driven by the KUMA runner, which
starts one process per Case, writes one JSON line per Input on the process's stdin and reads one answer
line per Input on its stdout.

**Change.** A third, non-interactive front end in a new package `com.musicmind.eval`:

- `EvalSessionApp` is the process entry point for `--eval-session`. It reads one JSON object per line
  (`id`, `input`, `otlp`), answers each with one JSON line carrying the matching `id`, the agent's
  answer and the real export outcome, keeps stdout for those lines only, writes every diagnostic to
  stderr, exits 0 at end of file and nonzero when the Case cannot be run.
- `EvalSession` owns the one MusicMind session a Case uses. The controller, the conversation and the
  business state are built once, outside the Input loop, and every Input of the Case goes through them.
- `CliApp.runLine(String)` was added so the evaluation hands each Input to the existing dispatcher
  instead of duplicating it. `evalJar` in `build.gradle` builds `build/libs/musicmind-eval.jar`, the
  same contents as `cliJar` with the evaluation main class.

**Reason.** The instructions require the real agent to be evaluated, with state kept across all Inputs
of a Case, and explicitly allow a dedicated evaluation entry point. Routing each Input through
`CliApp.runLine` means an evaluated Input takes exactly the same path through `AppController` as a typed
command, so what KUMA judges is the shipped agent and not an evaluation-only reimplementation of it.

**Impact.** No change to the behaviour of the CLI or the GUI; `runLine` is the code the interactive
session and the task-file mode already ran. Two boundaries are specific to evaluation: the agent's
output is captured into the answer string so it never mixes with the protocol's stdout, and the agent's
interactive prompts (the F11 negotiation, the restore confirmation) read from a stream already at end of
file, so they cancel instead of consuming the protocol's stdin. A failure inside the agent on one Input is
answered as that Input's result, with whatever the agent printed before it failed and the cause on stderr,
so one bad Input cannot end a generated Case and leave the rest of it unanswered (BR-03); an `Error` is
still allowed to end the session. One answer is capped at `eval.maxAnswerChars` characters and says how
much was cut, because the runner silently discards any stdout line over 1 MiB and reports it as a stopped
session. Twenty-one tests cover the protocol and the session; `text.evalNoOutput`,
`text.evalInputFailed` and `text.evalAnswerTruncated` carry the three new user-visible sentences.

## 2. Telemetry capture is reported as missing

**Original.** Stage 2 had no OpenTelemetry integration. `OpenAiProvider` calls the provider over a
hand-written `java.net.http` client.

**Change.** `telemetry_export_ok` is reported as `false` for every Input, with a capture note on stderr,
and the gap is stated in `kuma/requirement.md` and in BR "Capture".

**Reason.** The KUMA guide (Section 3) states that a custom client built on the JDK HTTP client has no
automatic instrumentation, and that returning the real answer with a false or absent export flag is
allowed, while claiming an export that did not happen is not. Reporting the gap is the honest option and
keeps the judge's evidence findings meaningful.

**Impact.** Model and tool spans are expected to be absent from the evidence, so a Case may be judged
`insufficient_evidence` on that basis. Such a verdict is recorded as given, not re-presented as a pass.
Adding a supported instrumentation path is possible later and is listed as a limitation for now.

## 3. The evaluated agent runs without Spotify or PostgreSQL

**Original.** MusicMind signs in to Spotify through Authorization Code with PKCE, which opens a browser,
and stores records in PostgreSQL.

**Change.** None to the code: the container is given no Spotify credentials and no database server, and
`kuma/requirement.md` declares the resulting initial session state — signed out, no stored history — and
says that commands needing either report the capability as unavailable.

**Reason.** Spotify's development mode requires interactive browser consent, which cannot happen inside
the evaluation container, and the instructions require the profile to state the actual initial state and
any mock limitations. A declared limit is testable; an undeclared one produces Cases the agent cannot
pass for reasons the Judge cannot see.

**Impact.** Cases that assume an existing playlist, snapshot or listening history are expected to be
refused with that explanation, and BR-13 makes that an explicit requirement rather than a failure.

## Outstanding work

The AI collaboration sessions that report Section 2 requires are prompted in
`docs/STAGE3_AI_PROMPTS.md`, and their excerpts belong in `docs/stage3-ai/`. Codex is only the
instructions' example: David Dai confirmed by email on 6 Dec 2026 that Claude may be used instead, so the
prompts are written for whichever assistant runs them and Section 2 names the one used.

1. Confirm the Strategy Group id and version against `kuma strategies list --output catalog.json`.
2. Install Docker, build the image and run the preflight self-check with MusicMind's own inputs.
3. Run ten official Cases, keeping each `run_<id>-case.json` and `run_<id>.json` pair.
4. Review the ten Cases individually (01 to 10) against the behavioural requirements.
5. Fix the important problems found, rerun the relevant checks, and record before and after.
6. Write `docs/report/stage3-report.pdf` with the five required sections.
