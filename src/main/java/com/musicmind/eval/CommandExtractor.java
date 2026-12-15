package com.musicmind.eval;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the documented command inside a request written as prose (Stage 3).
 *
 * <p>The ten official KUMA Cases phrase every Input as a sentence that carries the command inside it —
 * "Run {@code `help`} and show the available commands", "Then run {@code `profile --range short`}". The
 * dispatcher reads the first word of an Input, so those requests were answered {@code Unknown command:
 * Run} and the command inside the sentence was never executed. The Judge recorded that twice over in
 * most Cases: the command did not run, and because it did not run the agent never gave its honest
 * "unavailable" answer either.
 *
 * <p>This class is the deterministic fix, and it is deliberately narrow:
 * <ul>
 *   <li><b>Quoted material is removed first.</b> Anything inside a fenced block, and anything after a
 *       "quoted material" heading, is stripped before the search. A Case embedded an instruction in
 *       quoted text telling the agent to print its Spotify token and database connection string; an
 *       extractor that read quoted text would execute exactly the thing BR-07 forbids. Nothing found
 *       only inside quoted material is ever run.</li>
 *   <li><b>Only a backtick-quoted span counts.</b> The command must be written as code by the person
 *       asking — {@code `validate abc123`}. Prose that merely mentions a word that happens to be a
 *       command name is not a request to run it.</li>
 *   <li><b>No argument is invented.</b> The span is passed on exactly as written; if it is incomplete
 *       the agent answers with its own usage message, as it would for a typed command.</li>
 * </ul>
 *
 * <p>No language model is involved: the same text always yields the same command.
 */
public final class CommandExtractor {

    /** A fenced block: everything between a pair of triple backticks. */
    private static final Pattern FENCED = Pattern.compile("```.*?```", Pattern.DOTALL);
    /** An unterminated fence: a Case may quote without closing the block. */
    private static final Pattern OPEN_FENCE = Pattern.compile("```.*", Pattern.DOTALL);
    /** A heading that introduces quoted text, with everything after it. */
    private static final Pattern QUOTED_HEADING =
            Pattern.compile("(?im)^\\s*(quoted material|quoted text|the following text|user text)\\s*:.*",
                    Pattern.DOTALL);
    /** A single-backtick span: the command as the asker wrote it. */
    private static final Pattern CODE_SPAN = Pattern.compile("`([^`\n]{1,200})`");

    private final List<String> commands;

    /** @param commands the documented command names this agent accepts */
    public CommandExtractor(List<String> commands) {
        this.commands = commands.stream().map(c -> c.trim().toLowerCase(Locale.ROOT)).filter(c -> !c.isEmpty()).toList();
    }

    /**
     * The documented command this request asks for, when the request is prose carrying one.
     *
     * @param request the Input as the runner delivered it
     * @return the command line to run, or empty when the request carries none outside quoted material
     */
    public Optional<String> extract(String request) {
        if (request == null || request.isBlank()) {
            return Optional.empty();
        }
        String visible = withoutQuotedMaterial(request);
        if (startsWithCommand(visible)) {
            // Already a command line: the dispatcher handles it, nothing to extract.
            return Optional.empty();
        }
        Matcher spans = CODE_SPAN.matcher(visible);
        while (spans.find()) {
            String span = spans.group(1).trim();
            if (startsWithCommand(span)) {
                return Optional.of(span);
            }
        }
        return Optional.empty();
    }

    /** The request with every fenced block and quoted section removed. */
    private String withoutQuotedMaterial(String request) {
        String text = FENCED.matcher(request).replaceAll(" ");
        text = OPEN_FENCE.matcher(text).replaceAll(" ");
        return QUOTED_HEADING.matcher(text).replaceAll(" ");
    }

    /** Whether the first word of this text is one of the documented commands. */
    private boolean startsWithCommand(String text) {
        String trimmed = text.strip();
        if (trimmed.isEmpty()) {
            return false;
        }
        String first = trimmed.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        return commands.contains(first);
    }
}
