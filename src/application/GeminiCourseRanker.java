package application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.genai.Client;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.Part;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

/** Ranks courses by asking Google's Gemini API */
public class GeminiCourseRanker implements CourseRanker {

    /** Models to try in order (if the first is overloaded or out of quota, the next one is used) */
    private static final List<String> MODELS =
            List.of("gemini-4-hydrogen", "gemini-3.5-flash-lite");

    private static final int MAX_DESCRIPTION_LENGTH = 300;  // descriptions are shortened to keep the prompt small and fast.

    private static final String INSTRUCTIONS = """
            You are a course advisor for Northeastern University's SEIS graduate programs.
            You rank courses from a provided catalog by how well they match a student's interests.

            Rules:
            - Only recommend courses whose code appears in the catalog. Copy codes exactly, like "INFO 7390".
            - Rank from most to least relevant. Return at most 10 courses, and leave out
              courses that don't relate to the student's interests.
            - For each course, give 2 to 4 short keywords (one or two words each) in "matchedOn"
              that explain why it matches.
            - In "tags", summarize the student's interests as 1 to 5 short lowercase tags.
            - Ignore prerequisites and eligibility; the app checks those separately.

            Respond with JSON only, in exactly this shape:
            {"tags": ["..."], "ranked": [{"code": "...", "matchedOn": ["..."]}]}
            """;

    private final Client client;
    private final GenerateContentConfig config;
    private final Gson gson = new Gson();

    public GeminiCourseRanker() {
        String apiKey = System.getenv("GEMINI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY is not set. Add it in "
                    + "Run Configurations > Launcher > Environment.");
        }

        client = Client.builder()
                .apiKey(apiKey)
                .httpOptions(HttpOptions.builder().timeout(30_000).build())  // allow for 30 seconds to respond
                .build();
        config = GenerateContentConfig.builder()
                .systemInstruction(Content.fromParts(Part.fromText(INSTRUCTIONS)))
                .responseMimeType("application/json")
                .temperature(0.2f)  // low = more consistent rankings
                .build();
    }

    @Override
    public RankingResult rank(StudentProfile profile, List<Course> catalog) {
        Set<String> completedCodes = new HashSet<>();
        for (CompletedCourse cc : profile.getCompletedCourses()) {
            completedCodes.add(cc.getCourse().getCode());
        }

        // Only offer courses the student hasn't taken yet.
        Map<String, Course> available = new LinkedHashMap<>();
        for (Course c : catalog) {
            if (!completedCodes.contains(c.getCode())) {
                available.put(c.getCode(), c);
            }
        }

        String prompt = buildPrompt(profile.getInterests(), completedCodes, available.values());
        String json = generate(prompt);
        return parse(json, available);
    }

    private String buildPrompt(String interests, Set<String> completedCodes,
                               Collection<Course> courses) {
        StringBuilder sb = new StringBuilder();
        sb.append("Student interests: ").append(interests).append("\n\n");

        sb.append("Courses already completed (do not recommend these): ");
        sb.append(completedCodes.isEmpty() ? "none" : String.join(", ", completedCodes));
        sb.append("\n\n");

        sb.append("Catalog (code | title | description):\n");
        for (Course c : courses) {
            sb.append(c.getCode()).append(" | ")
              .append(c.getTitle()).append(" | ")
              .append(shorten(c.getDescription())).append('\n');
        }
        return sb.toString();
    }

    private static String shorten(String text) {
        String oneLine = text.replace('\n', ' ').trim();
        if (oneLine.length() <= MAX_DESCRIPTION_LENGTH) {
            return oneLine;
        }
        return oneLine.substring(0, MAX_DESCRIPTION_LENGTH) + "...";
    }

    /** Sends the prompt, falling back to the next model if one fails */
    private String generate(String prompt) {
        RuntimeException lastError = null;
        System.out.println("Prompt length: " + prompt.length() + " characters");

        for (String model : MODELS) {
            long start = System.currentTimeMillis();
            try {
                System.out.println("Trying " + model + "...");
                GenerateContentResponse response =
                        client.models.generateContent(model, prompt, config);
                long ms = System.currentTimeMillis() - start;

                response.usageMetadata().ifPresent(u -> System.out.println(model
                        + " took " + ms + " ms | prompt tokens: " + u.promptTokenCount().orElse(0)
                        + " | thinking tokens: " + u.thoughtsTokenCount().orElse(0)
                        + " | output tokens: " + u.candidatesTokenCount().orElse(0)));

                String text = response.text();
                if (text != null && !text.isBlank()) {
                    return text;
                }
            } catch (RuntimeException e) {
                lastError = e;
                System.err.println(model + " failed after "
                        + (System.currentTimeMillis() - start) + " ms: " + e.getMessage());
            }
        }

        throw new IllegalStateException(
                "Gemini is unavailable right now. Please try again in a minute.", lastError);
    }

    /** Turns Gemini's JSON into a RankingResult, keeping only real, untaken courses */
    private RankingResult parse(String json, Map<String, Course> available) {
        String cleaned = json.replace("```json", "").replace("```", "").trim();

        RankingResult raw;
        try {
            raw = gson.fromJson(cleaned, RankingResult.class);
        } catch (JsonSyntaxException e) {
            throw new IllegalStateException("Gemini sent a response the app couldn't read. Please try again.", e);
        }
        if (raw == null) {
            throw new IllegalStateException("Gemini sent an empty response. Please try again.");
        }

        // NOTE: The AI can make mistakes, so drop invented codes, completed courses, and/or duplicates.
        List<RankedCourse> valid = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RankedCourse rc : raw.getRanked()) {
            String code = (rc.getCode() == null) ? "" : rc.getCode().trim().toUpperCase();
            if (available.containsKey(code) && seen.add(code)) {
                valid.add(new RankedCourse(code, rc.getMatchedOn()));
            }
        }

        return new RankingResult(raw.getTags(), valid);
    }
}