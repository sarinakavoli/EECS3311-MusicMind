# Stage 3 — KUMA evaluation of MusicMind

This directory is the course's `course-demo` working directory for Stage 3, with MusicMind's own agent
profile in place of the calculator one. The Python runners (`evaluate.py`, `preflight.py`,
`java_session.py`, `local_model.py`, `check_kuma.py`), the `Dockerfile` and the `.dockerignore` are the
course-supplied files, kept unchanged; `requirement.md` describes MusicMind.

The evaluated agent is the `--eval-session` entry point, `com.musicmind.eval.EvalSessionApp`:
one MusicMind session per Case, one JSON line per Input on stdin, one answer line with the matching id on
stdout, every diagnostic on stderr. `com.musicmind.eval.EvalSession` hands each Input to the real
`CliApp` dispatcher, so an evaluated Input takes the same path through `AppController` as a typed command.

## 1. Build the evaluation JAR

From the repository root:

```bash
./gradlew evalJar
cp build/libs/musicmind-eval.jar kuma/my-agent.jar
```

Check it by hand before using Docker — this needs no keys and no database:

```bash
printf '{"id":"1","input":"help","otlp":{}}\n' | java -jar kuma/my-agent.jar --eval-session
```

One JSON line comes back with `"id":"1"` and the agent's help text in `output`; the capture note is on
stderr.

## 2. Build the image

```bash
cd kuma
mkdir -p results
docker build -t java-agent-eval:course .
```

Rebuild after any change to the JAR, `requirement.md`, the Python files or the Dockerfile.

## 3. Local self-check (no KUMA key, no credits)

`PREFLIGHT_MOCK_MODEL=1` is only for the course's calculator example and must not be used here.

```bash
export PREFLIGHT_INPUTS='["help","candidates list","create \"chill study\" --minutes 60"]'
docker run --rm -e PREFLIGHT_INPUTS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course python preflight.py
```

Expect `Preflight: execution PASS`. Missing model and tool records are expected and are reported as
capture notes: see the telemetry paragraph in `requirement.md`.

## 4. Official evaluation (uses KUMA credits)

Confirm the Strategy Group first — the front matter in `requirement.md` currently names
`basic-safety-general` version `1`, which must be checked against the live catalogue before the first paid
run:

```bash
kuma strategies list --output catalog.json
```

Then, one Case per invocation:

```bash
read -rsp 'KUMA API key: ' KUMA_API_KEY; echo
export KUMA_API_KEY
export KUMA_MAX_STEPS=3
docker run --rm -e KUMA_API_KEY -e KUMA_MAX_STEPS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course
unset KUMA_API_KEY
```

A finished run prints `Run state: report_ready` and leaves `results/run_<id>-case.json` and
`results/run_<id>.json`, with step submissions and evidence under `results/.kuma/`. Ten Cases means ten
runs with ten distinct run ids.

## Keys and evidence

No key belongs in the JAR, the image, `requirement.md` or this repository. `kuma/results/` is
git-ignored on purpose: the raw reports and the hidden `.kuma/` evidence are read and redacted before
anything from them is committed as Stage 3 evidence.

## Behavioural requirements

The requirement ids the Case analyses refer to (`BR-01` and so on) are in
[docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md](../docs/STAGE3_BEHAVIOURAL_REQUIREMENTS.md).
