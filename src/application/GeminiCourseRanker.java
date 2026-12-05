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

/** Ranking courses by asking Google's Gemini API */
public class GeminiCourseRanker implements CourseRanker {

    private static final List<String> MODELS = List.of("gemini-4-hydrogen", "gemini-3.5-flash-lite");

    private static final int MAX_DESCRIPTION_LENGTH = 300;

    private static final String INSTRUCTIONS = """
            You are a course advisor for Northeastern University's SEIS graduate programs.
            You rank courses from a provided catalog by how well they match a student's interests.

            Rules:
            - Only recommend courses that appear in the catalog. Copy codes exactly, like "INFO 7390",
              and copy titles exactly as written in the catalog.
            - Some codes (special topics, like "INFO 7375") are shared by several different courses
              with different titles. Each one is a separate course, so always return the title too.
            - Rank from most to least relevant. Return at most 10 courses, and leave out
              courses that don't relate to the student's interests.
            - For each course, give 2 to 4 short keywords (one or two words each) in "matchedOn"
              that explain why it matches.
            - In "tags", summarize the student's interests as 1 to 5 short lowercase tags.
            - Ignore prerequisites and eligibility; the app checks those separately.

            Respond with JSON only, in exactly this shape:
            {"tags": ["..."], "ranked": [{"code": "...", "title": "...", "matchedOn": ["..."]}]}
            """;

    private final Client client;
    private final GenerateContentConfig config;
    private final Gson gson = new Gson();  // converts JSON text into Java objects

    public GeminiCourseRanker() {
        String apiKey = System.getenv("GEMINI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY is not set. Add it in " +
                                            "Run Configurations > Launcher > Environment.");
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
        Set<String> completedKeys = new HashSet<>();
        List<String> completedLabels = new ArrayList<>();
        for (CompletedCourse cc : profile.getCompletedCourses()) {
            Course done = cc.getCourse();
            completedKeys.add(key(done.getCode(), done.getTitle()));
            completedLabels.add(done.getCode() + " (" + done.getTitle() + ")");
        }

        Map<String, Course> available = new LinkedHashMap<>();  // remember the order items were added (and stay sorted)
        for (Course c : catalog) {
            String k = key(c.getCode(), c.getTitle());
            if (!completedKeys.contains(k)) {
                available.put(k, c);
            }
        }

        String prompt = buildPrompt(profile.getInterests(), completedLabels, available.values());
        String json = generate(prompt);
        return parse(json, available);
    }

    private static String key(String code, String title) {
        return normalize(code) + "|" + normalize(title);
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim().toUpperCase().replaceAll("\\s+", " ");
    }

    private String buildPrompt(String interests, List<String> completedLabels, Collection<Course> courses) {
        StringBuilder sb = new StringBuilder();
        sb.append("Student interests: ").append(interests).append("\n\n");

        sb.append("Courses already completed (do not recommend these exact courses): ");
        sb.append(completedLabels.isEmpty() ? "none" : String.join(", ", completedLabels));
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

    /** Turns Gemini's JSON into a RankingResult, keeping only untaken courses */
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

        List<RankedCourse> valid = new ArrayList<>();
        if (raw.getRanked() == null) {
            return new RankingResult(raw.getTags(), valid);
        }

        // Note: The AI can make mistakes, so drop invented codes, completed courses, and/or duplicates
        Set<String> seen = new HashSet<>();
        for (RankedCourse rc : raw.getRanked()) {
            Course match = findAvailableCourse(rc.getCode(), rc.getTitle(), available);
            if (match == null) {
                continue; // invented or already completed
            }

            String matchKey = key(match.getCode(), match.getTitle());
            if (seen.contains(matchKey)) {
                continue; // Gemini listed this course twice
            }
            seen.add(matchKey);

            valid.add(new RankedCourse(match.getCode(), match.getTitle(), rc.getMatchedOn()));
        }

        return new RankingResult(raw.getTags(), valid);
    }

    /** Finds the available course Gemini meant or returns null if there isn't one */
    private Course findAvailableCourse(String code, String title, Map<String, Course> available) {
        // The code and title both match exactly
        Course exact = available.get(key(code, title));
        if (exact != null) {
            return exact;
        }

        // Title missing or reworded: accept it only if just ONE available course has this code.
        // If several special topics share the code, we can't tell which one Gemini meant.
        Course onlyMatch = null;
        int count = 0;
        for (Course c : available.values()) {
            if (normalize(c.getCode()).equals(normalize(code))) {
                onlyMatch = c;
                count++;
            }
        }

        if (count == 1) {
            return onlyMatch;
        }
        return null;
    }
}