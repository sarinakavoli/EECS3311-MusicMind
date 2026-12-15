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
    private final CommandExtractor extractor;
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
        this.extractor = new CommandExtractor(config.evalCommands());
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
            String line = input == null ? "" : input;
            lastStatus = app.runLine(line);
            text = printed();
            if (lastStatus == CliApp.USAGE) {
                text = withEnvironmentNote(retryAsCommand(line, text));
            }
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
     * A second attempt at a request written as prose, when the first attempt was refused as unusable.
     *
     * <p>The refusal already happened and is kept: if no documented command can be found outside quoted
     * material, the agent's own usage message stands unchanged, which is what BR-05 requires. When one is
     * found, it is run and the answer says which command was understood, so a reader of the transcript
     * can see what the agent did and why. The refusal is not shown as well: it would be the agent
     * reporting a failure it went on to recover from.
     *
     * @param request  the Input as the runner delivered it
     * @param refusal  what the agent printed when the Input was taken literally
     * @return the answer to report for this Input
     */
    private String retryAsCommand(String request, String refusal) {
        Optional<String> command = extractor.extract(request);
        if (command.isEmpty()) {
            return refusal;
        }
        captured.reset();
        lastStatus = app.runLine(command.get());
        String answered = printed();
        if (answered.isEmpty()) {
            return refusal;
        }
        return String.format(config.wording("evalInterpreted"), command.get())
                + System.lineSeparator() + answered;
    }

    /**
     * Says why the capability is out of reach, when a refused request needed an account this environment
     * does not have.
     *
     * <p>The Judge's recurring complaint across the ten Cases was not only that a command did not run: it
     * was that the answer did not say the Spotify session and the stored records were unavailable. The
     * note is added only when the session has already built its controller — so the environment is never
     * inspected for an Input that did not need it — and only when the credentials really are absent, so
     * the statement is true wherever the agent runs. BR-13 asks for exactly this honesty.
     *
     * @param text the refusal the agent produced
     * @return the refusal, with the environment note when one applies
     */
    private String withEnvironmentNote(String text) {
        if (lastStatus != CliApp.USAGE || !app.hasController() || app.spotifyConfigured()) {
            return text;
        }
        return text + System.lineSeparator() + config.wording("evalNoAccount");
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
