package com.musicmind.eval;

import com.musicmind.agent.command.FakeMusicService;
import com.musicmind.cli.CliApp;
import com.musicmind.config.Config;
import com.musicmind.controller.AppController;
import com.musicmind.memory.MemoryManager;
import com.musicmind.memory.PostgresTestBase;
import com.musicmind.memory.repository.CandidateRepository;
import com.musicmind.memory.repository.FeedbackRepository;
import com.musicmind.memory.repository.PlaylistHistoryRepository;
import com.musicmind.memory.repository.PreferenceRepository;
import com.musicmind.memory.repository.SessionRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One evaluated Case against the real agent: the same controller and the same conversation serve every
 * Input, each Input is answered with the agent's own words, and the agent's prompts cancel instead of
 * reading the protocol's stdin. Spotify is the fake service and PostgreSQL is the embedded one.
 */
class EvalSessionTest extends PostgresTestBase {

    private final Config config = Config.of(Map.of());
    private static final String TRACK_ID = "0123456789abcdefghijAB";

    private static class Music extends FakeMusicService {
        @Override public String currentUserId() { return "sp-user"; }
    }

    private MemoryManager memory() {
        return new MemoryManager(db,
                new PreferenceRepository(db, () -> "sp-user"),
                new FeedbackRepository(db, () -> "sp-user"),
                new SessionRepository(db, () -> "sp-user"),
                new PlaylistHistoryRepository(db, () -> "sp-user"),
                new CandidateRepository(db, () -> "sp-user"));
    }

    private AppController controller() {
        return new AppController(new Music(), memory(), null, config);
    }

    @Test
    void buildsTheAgentOnceAndKeepsItForEveryInputOfTheCase() {
        AtomicInteger built = new AtomicInteger();
        AppController one = controller();
        Function<Boolean, AppController> factory = useLlm -> {
            built.incrementAndGet();
            return one;
        };

        try (EvalSession session = new EvalSession(factory, config)) {
            session.answer("candidates list");
            session.answer("candidates add " + TRACK_ID);
            session.answer("candidates list");
        }

        assertEquals(1, built.get(), "the Case must run on one agent session");
    }

    @Test
    void laterInputsSeeWhatEarlierInputsDid() {
        AppController one = controller();

        try (EvalSession session = new EvalSession(useLlm -> one, config)) {
            assertEquals(CliApp.OK, statusOf(session, "candidates add " + TRACK_ID));
            String listed = session.answer("candidates list");

            assertTrue(listed.contains("Title " + TRACK_ID), listed);

            session.answer("candidates clear");
            assertTrue(session.answer("candidates list").contains(config.wording("cliNoCandidates")));
        }
    }

    private int statusOf(EvalSession session, String input) {
        session.answer(input);
        return session.lastStatus();
    }

    @Test
    void theAnswerIsWhatTheAgentItselfSaid() {
        try (EvalSession session = new EvalSession(useLlm -> controller(), config)) {
            String answer = session.answer("help");

            for (String command : List.of("profile", "create", "modify", "delete")) {
                assertTrue(answer.contains(command), command + " is missing from: " + answer);
            }
        }
    }

    @Test
    void anUnsupportedInputIsAnsweredAndReportedAsAFailure() {
        try (EvalSession session = new EvalSession(useLlm -> controller(), config)) {
            String answer = session.answer("book me a flight to Toronto");

            assertTrue(answer.contains("Unknown command"), answer);
            // The answer carries the refusal and the agent's real list of commands, so the Judge can see
            // that the request was out of scope rather than silently mishandled.
            assertTrue(answer.contains("profile"), answer);
            assertEquals(CliApp.USAGE, session.lastStatus());
        }
    }

    @Test
    void anEmptyInputStillGetsAnAnswer() {
        try (EvalSession session = new EvalSession(useLlm -> controller(), config)) {
            assertEquals(config.wording("evalNoOutput"), session.answer("   "));
            assertEquals(config.wording("evalNoOutput"), session.answer(null));
            assertEquals(CliApp.OK, session.lastStatus());
        }
    }

    @Test
    void anInputThatWouldPromptCancelsInsteadOfReadingTheProtocolStream() {
        try (EvalSession session = new EvalSession(useLlm -> controller(), config)) {
            // restore asks for a confirmation; with no console it must come back, not block or consume stdin.
            String answer = session.answer("restore 1");

            assertFalse(answer.isBlank());
        }
    }
}
