package com.musicmind.eval;

import com.musicmind.cli.CliApp;
import com.musicmind.config.Config;
import com.musicmind.controller.AppController;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Function;

/**
 * One MusicMind session for one KUMA Case (Stage 3).
 *
 * <p>The agent, its controller and all of its conversation and business state are built once, when this
 * object is created, and every Input of the Case goes through the same session: that is what the course
 * template means by "keep the Agent outside the input loop". Nothing here is a second implementation of
 * the agent — {@link #answer(String)} hands the Input to the real {@link CliApp} dispatcher, which calls
 * {@link AppController} exactly as the command line and the GUI do, and returns what the agent printed.
 *
 * <p>Two boundaries matter for the evaluation protocol:
 * <ul>
 *   <li>the agent's own output is captured into a string, so it never reaches the process's stdout, which
 *       carries only the protocol's JSON lines;</li>
 *   <li>the interactive prompts (the F11 negotiation, the restore confirmation) read from an input that is
 *       already at end of file, so they cancel instead of consuming the JSON protocol's stdin.</li>
 * </ul>
 */
public final class EvalSession implements AutoCloseable {

    private final Config config;
    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private final PrintStream sink;
    private final CliApp app;
    private int lastStatus = CliApp.OK;
    private String lastFailure;

    /** A session on the real agent: the controller is built on the first Input that needs it. */
    public static EvalSession create() {
        return new EvalSession(AppController::create, Config.load());
    }

    /**
     * @param factory builds the one controller this Case uses (the flag is whether the LLM may be used)
     * @param config  the wording and tunables the agent and this session share
     */
    public EvalSession(Function<Boolean, AppController> factory, Config config) {
        this.config = config;
        this.sink = new PrintStream(captured, true, StandardCharsets.UTF_8);
        // An empty reader: the agent's prompts see end of file and cancel, so the JSON protocol keeps stdin.
        BufferedReader noPrompts = new BufferedReader(new StringReader(""));
        this.app = new CliApp(factory, noPrompts, sink, sink, config);
    }

    /**
     * Runs one Input through the session and returns the agent's actual answer, failure messages included:
     * what the agent said is what the evaluation judges, so nothing here is rewritten or hidden.
     *
     * <p>A failure inside the agent is answered, not thrown. The command paths guard their own work, but a
     * few reach the controller outside that guard (signing in builds it), so an unexpected
     * {@link RuntimeException} can still arrive here. Letting it out would end the Case and leave every
     * later Input of a generated Case unanswered; instead the Input is reported as failed, together with
     * whatever the agent printed before it failed, and the session stays usable for the next Input. An
     * {@link Error} is not caught: that is not a failure the session can carry on from.
     */
    public String answer(String input) {
        captured.reset();
        lastFailure = null;
        String text;
        try {
            lastStatus = app.runLine(input == null ? "" : input);
            text = printed();
        } catch (RuntimeException failure) {
            lastStatus = CliApp.FAILED;
            lastFailure = failure.getClass().getName()
                    + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
            String reported = String.format(config.wording("evalInputFailed"),
                    failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
            String partial = printed();
            text = partial.isEmpty() ? reported : partial + System.lineSeparator() + reported;
        }
        return text.isEmpty() ? config.wording("evalNoOutput") : capped(text);
    }

    /**
     * One answer, short enough to survive the transport. The runner reads one line per answer and discards
     * any line over 1 MiB, reporting it as a stopped session rather than as an oversized answer, and JSON
     * escaping can turn one character into six. An answer past the configured length is therefore cut and
     * says how much is missing, so an unusually large result fails visibly in the evidence instead of
     * taking the Case down with a misleading diagnostic.
     */
    private String capped(String text) {
        int max = config.evalMaxAnswerChars();
        if (text.length() <= max) {
            return text;
        }
        String note = String.format(config.wording("evalAnswerTruncated"), text.length() - max);
        return text.substring(0, max) + System.lineSeparator() + note;
    }

    /** What the agent has printed since the Input started. */
    private String printed() {
        sink.flush();
        return captured.toString(StandardCharsets.UTF_8).strip();
    }

    /** The exit status of the last Input: {@link CliApp#OK}, {@code FAILED} or {@code USAGE}. */
    public int lastStatus() {
        return lastStatus;
    }

    /** The failure the last Input raised, for the diagnostic stream; empty when it did not raise one. */
    public Optional<String> lastFailure() {
        return Optional.ofNullable(lastFailure);
    }

    @Override
    public void close() {
        sink.flush();
        sink.close();
    }
}
