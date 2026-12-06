package com.musicmind.eval;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/**
 * Stage 3 evaluation entry point: {@code java -jar my-agent.jar --eval-session}.
 *
 * <p>The KUMA runner ({@code java_session.py}) starts one of these per Case and writes one UTF-8 JSON
 * line per Input on stdin — {@code {"id":"1","input":"<question>","otlp":{...}}} — then reads one JSON
 * line per answer on stdout with the matching {@code id}. stdout carries nothing but those lines; every
 * diagnostic goes to stderr. End of file ends the Case: the session is closed and the process exits 0.
 * A failure that stops the session exits nonzero, as the protocol requires; a failure inside the agent on
 * one Input is answered as that Input's result and does not end the Case.
 *
 * <p>{@code telemetry_export_ok} reports the real export outcome, which is {@code false} here:
 * MusicMind's {@code OpenAiProvider} calls the provider over a hand-written {@code java.net.http}
 * client, and the course guide states that such a client has no automatic OpenTelemetry
 * instrumentation (Section 3). Rather than claim an export that did not happen, this entry point
 * reports the gap and returns the agent's actual answer, which the guide explicitly allows.
 */
public final class EvalSessionApp {

    static final String MODE = "--eval-session";
    private static final String USAGE = "Usage: java -jar my-agent.jar " + MODE;
    private static final String CAPTURE_NOTE =
            "Capture note: no automatic OTel instrumentation for this model client; "
            + "telemetry_export_ok is reported as false.";

    private static final Gson GSON = new Gson();

    private EvalSessionApp() {
    }

    public static void main(String[] args) {
        if (args.length != 1 || !args[0].equals(MODE)) {
            System.err.println(USAGE);
            System.exit(2);
        }
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PrintWriter out = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        System.exit(run(in, out, System.err, EvalSession::create));
    }

    /**
     * The protocol loop, with its streams and its session supplier handed in so the tests can drive it.
     *
     * @return 0 when the Case ended at end of file, 1 when the session could not be run
     */
    static int run(Reader requests, Writer responses, Appendable diagnostics, Supplier<EvalSession> sessions) {
        BufferedReader in = requests instanceof BufferedReader buffered ? buffered : new BufferedReader(requests);
        PrintWriter out = responses instanceof PrintWriter writer ? writer : new PrintWriter(responses, true);
        note(diagnostics, CAPTURE_NOTE);
        // One session, one agent, one conversation for the whole Case: built before the first Input.
        try (EvalSession session = sessions.get()) {
            String line;
            while ((line = in.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JsonObject request = parse(line);
                String id = text(request, "id");
                String input = text(request, "input");
                String answer = session.answer(input);
                // The answer carries the failure; the cause belongs on the diagnostic stream.
                session.lastFailure().ifPresent(cause -> note(diagnostics, "Input " + id + " failed: " + cause));
                JsonObject response = new JsonObject();
                response.addProperty("id", id);
                response.addProperty("output", answer);
                response.addProperty("telemetry_export_ok", false);
                out.println(GSON.toJson(response));
                out.flush();
                if (out.checkError()) {
                    throw new IllegalStateException("Response pipe closed");
                }
            }
            return 0;
        } catch (Exception error) {
            note(diagnostics, "Evaluation failed: " + error.getMessage());
            return 1;
        }
    }

    /** One request line as an object, or a failure: a malformed line is the runner's protocol error. */
    private static JsonObject parse(String line) {
        try {
            JsonObject request = GSON.fromJson(line, JsonObject.class);
            if (request == null) {
                throw new IllegalStateException("Empty request line");
            }
            return request;
        } catch (JsonParseException e) {
            throw new IllegalStateException("Request line is not one JSON object: " + e.getMessage(), e);
        }
    }

    private static String text(JsonObject request, String field) {
        if (!request.has(field) || request.get(field).isJsonNull()) {
            throw new IllegalStateException("Request is missing " + field);
        }
        return request.get(field).getAsString();
    }

    private static void note(Appendable diagnostics, String message) {
        try {
            diagnostics.append(message).append(System.lineSeparator());
            if (diagnostics instanceof java.io.Flushable flushable) {
                flushable.flush();
            }
        } catch (java.io.IOException ignored) {
            // a diagnostic that cannot be written must not end the Case
        }
    }
}
