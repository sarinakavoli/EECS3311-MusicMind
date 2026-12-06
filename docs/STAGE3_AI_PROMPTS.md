# Stage 3 — AI collaboration prompts for report Section 2

Section 2 of `stage3-report` needs representative prompt and response excerpts from three activities —
reading the repository, integrating or deploying the agent, and verifying the result — and, for each one,
how the work was reviewed, what was accepted or changed, and how the outcome was verified.

**Which assistant.** The Stage 3 instructions use Codex only as the example. David Dai confirmed by email
on 6 Dec 2026 that Claude is acceptable: "You could just use Claude. That codex was just example to
illustrate how to do so." So these prompts are written for whichever coding assistant you use; run them in
Claude Code unless you have a reason to use another. Say in Section 2 which assistant produced each
excerpt.

Run them in the repository root with the branch that holds the Stage 3 work checked out:

```
git checkout stage3-eval-entry-point
```

Before the first prompt, state the one rule that protects the keys:

```
Never open, read, print or quote .env, .env.*, .spotify-tokens.json, or any file holding a key or token.
If you need to know whether a credential is set, check that the environment variable is non-empty and say
only that. Do not put any key, token or password in a command, a file, a commit message or your answer.
```

## How to capture an excerpt

Save each session as you go: `docs/stage3-ai/01-read.md`, `02-integrate.md`, `03-verify.md`,
`04-profile.md`. Keep the prompt verbatim and the part of the answer the report quotes; a page of
reasoning is not an excerpt. Then write, in your own words, two or three sentences per activity: what you
checked, what you accepted or changed, and what you ran to confirm it. Read every saved file once more
before committing it — an assistant echoes file contents, and an echoed `.env` line is a leaked key.

---

## 1. Read the repository

The instructions ask for the assistant's own explanation of the project before it changes anything, and for that
explanation to be reviewed. This prompt is deliberately read-only.

```
Read this Java repository and explain it back to me. Do not change any file yet.

Tell me, with the file and line for each claim:
1. The real agent entry point: which class a user request enters, and which class decides what happens.
2. Where the session state lives: the conversation, the candidate tracks, the preferences and the
   playlist history, and which of those survive between requests.
3. The model configuration: which class calls the language model, how it is configured, and what the
   project forbids a prompt from containing.
4. The build command that produces a runnable jar, and the jar's main class.
5. Anything that needs a network, a key or a database server at runtime, and what happens when it is
   missing.

Then say which of those five you are least sure about and why.
```

**What to review in the answer.** Check each file and line it cites. The answers it should reach are
`CliApp` and `AppController` for (1), `AgentSession`, the `memory` repositories and `CandidatePool` for
(2), `OpenAiProvider` behind `LLMProvider` with the rule that no prompt carries Spotify titles, artist or
album names for (3), `./gradlew cliJar` or `evalJar` for (4), and Spotify, Last.fm, PostgreSQL and the
model key for (5). Note in the report any claim it got wrong — a disagreement you checked is better
evidence of review than a clean answer.

## 2. Integrate and deploy

The integration already exists on this branch, so the honest task is to review it against the course
template rather than to write it again. Give it the extracted `KUMA-Java/course-demo` directory as
well, so it can compare.

```
This repository already has a KUMA evaluation entry point: com.musicmind.eval.EvalSessionApp and
EvalSession, the evalJar task in build.gradle, and the kuma/ directory. The course template is in
<path to the extracted KUMA-Java/course-demo>, with EvalMain.java as its example entry point and
java_session.py as the runner that will drive mine.

Review my integration against that template and against java_session.py, and tell me where it is wrong
or fragile. Check specifically:
- one JSON line per response on stdout, with the id matching the request, and nothing else on stdout;
- one agent session per Case, with state kept across every Input;
- diagnostics on stderr only;
- exit 0 at end of file, nonzero when the session cannot run;
- what happens when a single Input fails inside the agent;
- whether telemetry_export_ok reports a real outcome rather than an assumed one.

Report findings first, with file and line. Propose a diff only for the ones you can justify, and explain
what each one fixes before you change anything.
```

**What to review.** Anything it proposes must be read as a diff and judged on whether it fixes a real
failure, not on whether it looks tidier. Two decisions on this branch are deliberate and it may argue
with them: `telemetry_export_ok` is `false` because the model client is a hand-written `java.net.http`
client with no automatic instrumentation, and the agent takes command-style input rather than free prose.
Both are declared in `kuma/requirement.md`. If you keep them, say so in the report and say why; if it
convinces you otherwise, record what changed your mind.

Then have it do the deployment steps with you:

```
Now build and deploy locally, one command at a time, showing me the output of each before the next:
./gradlew evalJar, copy build/libs/musicmind-eval.jar to kuma/my-agent.jar, then from kuma/ run
mkdir -p results and docker build -t java-agent-eval:course .
Stop and tell me if any step fails. Do not pass any key into the image.
```

## 3. Verify the result

```
Verify the evaluation entry point, and treat my claims as unproven until a command shows them.

1. Without Docker: pipe two JSON request lines into
   java -jar kuma/my-agent.jar --eval-session
   where the second Input depends on what the first one did, and show that each response carries the
   matching id, that the second Input sees the first one's effect, and that nothing but JSON lines
   reached stdout.
2. In the image: run preflight.py from kuma/ with PREFLIGHT_INPUTS set to three inputs my agent actually
   supports, mounting results/. Show the command and the full output.
3. Read the capture notes in that output and tell me which observations are missing and why.
4. Make one Input fail on purpose and show that the Case still answers the Inputs after it.

For each, give me the exact command and the result, and say what it proves and what it does not.
```

**What to review.** The point of (3) and (4) is the report: a `Preflight: execution PASS` with missing
model and tool records is the expected outcome here, not a problem to be explained away, and (4) is the
check that the review finding on PR #22 is really fixed. Save the commands and outputs — Section 1 of the
report needs the reproduction commands anyway.

## 4. Check the agent profile against the code

Worth one more session, because `requirement.md` is what KUMA generates Cases from: a profile that
overstates the agent produces Cases it cannot pass, and a profile that understates it wastes them.

```
Read kuma/requirement.md and docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md, then read the code they describe.
Where does the profile claim a capability or a limit that the code does not actually have, and where does
the code do something the profile does not mention? Quote the profile line and the code line for each.
Pay attention to the initial state the evaluation container starts in: no Spotify credentials, no
PostgreSQL server, and a model key only if one is passed in.
```

**What to review.** Fix the profile where the assistant is right, and record the corrections: an inaccurate
profile is the single most expensive mistake available here, because every Case generated from it costs
credits.
