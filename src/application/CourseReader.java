package application;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the team's comma-separated course files without discarding repeated codes. */
public class CourseReader {
    static Map<String, List<Course>> courseCatalog;

    public static final Map<String, String> SUBJECT_CODES = Map.of(
            "Computer Systems Engineering", "CSYE",
            "Data Architecture Management", "DAMG",
            "Information Systems Program", "INFO",
            "Telecommunication Systems", "TELE");

    public static void main(String[] args) throws IOException {
        courseCatalog = new CourseReader().read(
                Path.of("csye_courses.csv"), Path.of("info_courses.csv"),
                Path.of("damg_courses.csv"), Path.of("tele_courses.csv"));
        for (Map.Entry<String, List<Course>> entry : courseCatalog.entrySet()) {
            System.out.println(entry.getKey() + ": " + entry.getValue().size() + " course records");
            for (Course course : entry.getValue()) System.out.println(course);
        }
    }

    /** Groups all course records by subject. Duplicate codes remain in each list. */
    public Map<String, List<Course>> read(Path... files) throws IOException {
        Map<String, List<Course>> result = new LinkedHashMap<>();
        for (Path file : files) {
            for (Course course : readFile(file)) {
                String subject = course.getSubject() == null ? "" : course.getSubject().trim();
                String code = SUBJECT_CODES.get(subject);
                if (code == null) {
                    throw new IllegalArgumentException("Unknown subject '" + subject + "' in " + file
                            + ". Check the CSV subject spelling.");
                }
                result.computeIfAbsent(code, ignored -> new ArrayList<>()).add(course);
            }
        }
        return result;
    }

    private List<Course> readFile(Path file) throws IOException {
        String text = readText(file).replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        List<List<String>> rows = parseCSV(text);
        if (rows.isEmpty()) throw new IOException("Course file is empty: " + file);

        // Fail clearly if a Markdown table / TSV was accidentally named .csv.
        Map<String, Integer> columns = new HashMap<>();
        List<String> header = rows.get(0);
        for (int i = 0; i < header.size(); i++) columns.put(header.get(i).trim(), i);
        for (String needed : List.of("courseNumber", "title", "subject", "hours",
                "campus", "description", "prerequisites")) {
            if (!columns.containsKey(needed)) {
                throw new IOException("File " + file + " is not in the expected CSV format; missing: " + needed);
            }
        }

        List<Course> courses = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (String.join("", row).isBlank()) continue;
            try {
                courses.add(new Course(
                        get(row, columns, "courseNumber"),
                        get(row, columns, "title"),
                        get(row, columns, "subject"),
                        Double.parseDouble(get(row, columns, "hours")),
                        parseCampuses(get(row, columns, "campus")),
                        get(row, columns, "description"),
                        parsePrerequisites(get(row, columns, "prerequisites"))));
            } catch (IllegalArgumentException ex) {
                throw new IOException("Error in " + file + " at record " + (r + 1) + ": " + ex.getMessage(), ex);
            }
        }
        return courses;
    }

    private static String readText(Path file) throws IOException {
        try {
            return Files.readString(file);
        } catch (CharacterCodingException ex) {
            return new String(Files.readAllBytes(file), Charset.forName("windows-1252"));
        }
    }

    private static String get(List<String> row, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null) throw new IllegalArgumentException("Missing column: " + name);
        return index < row.size() ? row.get(index).trim() : "";
    }

    static List<String> parseCampuses(String value) {
        List<String> campuses = new ArrayList<>();
        if (value == null) return campuses;
        for (String campus : value.split("\\|")) {
            if (!campus.isBlank()) campuses.add(campus.trim());
        }
        return campuses;
    }

    /** Outer list = OR ('|'); inner list = AND ('&'). */
    static List<List<Prerequisite>> parsePrerequisites(String value) {
        List<List<Prerequisite>> options = new ArrayList<>();
        if (value == null || value.isBlank()) return options;
        for (String orPart : value.split("\\|", -1)) {
            List<Prerequisite> group = new ArrayList<>();
            for (String item : orPart.split("&", -1)) {
                String[] parts = item.split(":", 2);
                if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                    throw new IllegalArgumentException("Invalid prerequisite: '" + item.trim()
                            + "' (expected COURSE CODE:GRADE)");
                }
                group.add(new Prerequisite(parts[0].trim().toUpperCase().replaceAll("\\s+", " "),
                        parts[1].trim().toUpperCase()));
            }
            options.add(group);
        }
        return options;
    }

    /** Handles quoted commas, newlines and escaped quotation marks. */
    static List<List<String>> parseCSV(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else quoted = !quoted;
            } else if (c == ',' && !quoted) {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' && !quoted) {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else field.append(c);
        }
        if (quoted) throw new IllegalArgumentException("CSV contains an unclosed quoted field.");
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }
}
