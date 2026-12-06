package com.musicmind.eval;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.musicmind.config.Config;
import com.musicmind.controller.AppController;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Stage 3 JSON-line protocol: one response per Input with the matching id, stdout reserved for JSON,
 * diagnostics on stderr, 0 at end of file and nonzero when the Case cannot be run. Every Input here is
 * {@code help}, which the agent answers without a controller, so these tests need no database or network.
 */
class EvalSessionAppTest {

    private static final Gson GSON = new Gson();
    private final Config config = Config.of(Map.of());

    /** A session on the real dispatcher whose controller factory must never be called. */
    private EvalSession session() {
        Function<Boolean, AppController> none = useLlm -> {
            throw new AssertionError("help needs no controller");
        };
        return new EvalSession(none, config);
    }

    private record Result(int status, String out, String err) { }

    private Result run(String stdin) {
        StringWriter out = new StringWriter();
        StringBuilder err = new StringBuilder();
        int status = EvalSessionApp.run(new StringReader(stdin), out, err, this::session);
        return new Result(status, out.toString(), err.toString());
    }

    private List<JsonObject> responses(String out) {
        List<JsonObject> lines = new ArrayList<>();
        for (String line : out.split("\\R")) {
            if (!line.isBlank()) {
                lines.add(GSON.fromJson(line, JsonObject.class));
            }
        }
        return lines;
    }

    private static String request(String id, String input) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("input", input);
        o.add("otlp", new JsonObject());
        return GSON.toJson(o) + "\n";
    }

    @Test
    void answersEachInputOnceWithTheMatchingId() {
        Result r = run(request("1", "help") + request("2", "help") + request("3", "help"));

        assertEquals(0, r.status());
        List<JsonObject> lines = responses(r.out());
        assertEquals(3, lines.size(), r.out());
        assertEquals(List.of("1", "2", "3"), lines.stream().map(o -> o.get("id").getAsString()).toList());
        lines.forEach(o -> assertFalse(o.get("output").getAsString().isBlank()));
    }

    @Test
    void stdoutCarriesNothingButOneJsonObjectPerLine() {
        Result r = run(request("1", "help"));

        for (String line : r.out().split("\\R")) {
            if (!line.isBlank()) {
                assertTrue(GSON.fromJson(line, JsonObject.class).isJsonObject(), line);
            }
        }
        // The agent's own help text is inside the JSON string, never printed beside it.
        assertEquals(1, responses(r.out()).size());
        assertTrue(responses(r.out()).get(0).get("output").getAsString().contains("profile"));
    }

    @Test
    void reportsTheRealExportOutcomeWhichIsFalseForThisModelClient() {
        Result r = run(request("1", "help"));

        assertFalse(responses(r.out()).get(0).get("telemetry_export_ok").getAsBoolean());
        assertTrue(r.err().contains("Capture note"), r.err());
    }

    @Test
    void diagnosticsStayOnTheDiagnosticStream() {
        Result r = run(request("1", "help"));

        assertFalse(r.out().contains("Capture note"), r.out());
    }

    @Test
    void endOfFileEndsTheCaseWithStatusZero() {
        assertEquals(0, run("").status());
    }

    @Test
    void blankLinesBetweenInputsAreIgnored() {
        Result r = run("\n" + request("1", "help") + "\n\n" + request("2", "help"));

        assertEquals(0, r.status());
        assertEquals(2, responses(r.out()).size());
    }

    @Test
    void aMalformedRequestLineFailsTheCase() {
        Result r = run("not json\n");

        assertEquals(1, r.status());
        assertTrue(r.err().contains("Evaluation failed"), r.err());
        assertTrue(responses(r.out()).isEmpty());
    }

    @Test
    void aRequestWithoutAnIdFailsTheCase() {
        Result r = run("{\"input\":\"help\"}\n");

        assertEquals(1, r.status());
        assertTrue(r.err().contains("missing id"), r.err());
    }

    @Test
    void aRequestWithoutAnInputFailsTheCase() {
        Result r = run("{\"id\":\"1\"}\n");

        assertEquals(1, r.status());
        assertTrue(r.err().contains("missing input"), r.err());
    }

    @Test
    void theModeFlagIsTheOneTheRunnerUses() {
        assertEquals("--eval-session", EvalSessionApp.MODE);
    }
}
