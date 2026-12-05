package application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Standalone manual test screen for CoursePathView.
 * This does NOT call Gemini or depend on HomeController/ListController.
 * Run with the JavaFX Maven plugin using this class as the mainClass.
 */
public class CoursePathTestLauncher extends Application {

    private final Map<String, List<Course>> coursesByCode = new HashMap<>();
    private Stage window;
    private Scene testScene;

    @Override
    public void start(Stage stage) {
        window = stage;
        try {
            CourseReader reader = new CourseReader();
            List<Path> paths = new ArrayList<>();
            for (String file : List.of("csye_courses.csv", "info_courses.csv",
                    "damg_courses.csv", "tele_courses.csv")) {
                Path path = Path.of(file);
                if (Files.isRegularFile(path)) paths.add(path);
            }
            if (paths.isEmpty()) {
                throw new IOException("No course CSV files found in the project working directory.");
            }
            Map<String, List<Course>> catalog = reader.read(paths.toArray(new Path[0]));
            for (Map.Entry<String, List<Course>> entry : catalog.entrySet()) {
                for (Course course : entry.getValue()) {
                    coursesByCode.computeIfAbsent(normalize(entry.getKey() + " " + course.getCourseNumber()),
                            k -> new ArrayList<>()).add(course);
                }
            }
        } catch (IOException | RuntimeException ex) {
            new Alert(Alert.AlertType.ERROR, "Cannot load CSV files: " + ex.getMessage()).showAndWait();
            return;
        }

        Label title = new Label("Course Path — Standalone Testing");
        title.setStyle("-fx-font-size: 21px; -fx-font-weight: bold;");
        Label note = new Label("Test your own page without waiting for Kelly or Nana. No Gemini API is needed.");
        note.setWrapText(true);

        ComboBox<String> scenarios = new ComboBox<>();
        scenarios.getItems().addAll(
                "INFO 7390 — INFO 5100 passed (A)",
                "INFO 7390 — INFO 6105 passed (B)",
                "INFO 7390 — INFO 6105 too low (C)",
                "INFO 6105 — no courses completed (OR prerequisites)",
                "INFO 6105 — INFO 5100 passed (B-)",
                "CSYE 6200 — no courses completed",
                "INFO 7375 — repeat special topic (different title)",
                "Custom values (edit below)");
        scenarios.setMaxWidth(Double.MAX_VALUE);

        TextField targetCode = new TextField("INFO 7390");
        TextField targetTitle = new TextField();
        targetTitle.setPromptText("Optional: exact title, for special topics");
        TextField completed = new TextField("INFO 5100=A");
        TextField interests = new TextField("machine learning, cloud computing");
        TextArea tags = new TextArea("machine learning, data science");
        tags.setPrefRowCount(2);
        tags.setWrapText(true);

        scenarios.setOnAction(e -> {
            int idx = scenarios.getSelectionModel().getSelectedIndex();
            switch (idx) {
                case 0 -> { targetCode.setText("INFO 7390"); targetTitle.clear(); completed.setText("INFO 5100=A"); }
                case 1 -> { targetCode.setText("INFO 7390"); targetTitle.clear(); completed.setText("INFO 6105=B"); }
                case 2 -> { targetCode.setText("INFO 7390"); targetTitle.clear(); completed.setText("INFO 6105=C"); }
                case 3 -> { targetCode.setText("INFO 6105"); targetTitle.clear(); completed.clear(); }
                case 4 -> { targetCode.setText("INFO 6105"); targetTitle.clear(); completed.setText("INFO 5100=B-"); }
                case 5 -> { targetCode.setText("CSYE 6200"); targetTitle.clear(); completed.clear(); }
                case 6 -> {
                    targetCode.setText("INFO 7375");
                    targetTitle.setText("ST: Building AI Applications");
                    completed.setText("INFO 5100=A; INFO 7375 | ST: Prompt Engr & Agentic AI=A-");
                }
                default -> { }
            }
        });
        scenarios.getSelectionModel().select(0);

        Label help = new Label("Completed courses format: INFO 5100=A; CSYE 6200=B- (use semicolons to separate). "
                + "For a special topic add the title after |, e.g. INFO 7375 | ST: Prompt Engr & Agentic AI=A");
        help.setWrapText(true);
        help.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11px;");

        Button open = new Button("Open Course Path →");
        open.setDefaultButton(true);
        open.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-padding: 9 16;");
        open.setOnAction(e -> {
            try {
                String code = normalize(targetCode.getText());
                String wantedTitle = targetTitle.getText().trim();
                Course targetCourse = find(code, wantedTitle);
                if (targetCourse == null) {
                    throw new IllegalArgumentException(wantedTitle.isEmpty()
                            ? "Course not found in your CSV files: " + code
                            : "No " + code + " titled \"" + wantedTitle + "\" in your CSV files.");
                }

                List<CompletedCourse> finished = new ArrayList<>();
                for (String entry : completed.getText().split(";")) {
                    if (entry.isBlank()) continue;
                    // Split on the LAST '=' so titles are left intact.
                    int eq = entry.lastIndexOf('=');
                    if (eq < 0 || entry.substring(eq + 1).isBlank()) {
                        throw new IllegalArgumentException("Use COURSE=GRADE, for example INFO 5100=A");
                    }
                    String[] codeAndTitle = entry.substring(0, eq).split("\\|", 2);
                    String finishedCode = normalize(codeAndTitle[0]);
                    String finishedTitle = codeAndTitle.length == 2 ? codeAndTitle[1].trim() : "";
                    Course c = find(finishedCode, finishedTitle);
                    if (c == null) {
                        throw new IllegalArgumentException("Completed course is missing from CSV: " + finishedCode
                                + (finishedTitle.isEmpty() ? "" : " (" + finishedTitle + ")"));
                    }
                    finished.add(new CompletedCourse(c, entry.substring(eq + 1).trim().toUpperCase()));
                }

                List<String> matchedOn = new ArrayList<>();
                for (String tag : tags.getText().split(",")) {
                    if (!tag.isBlank()) matchedOn.add(tag.trim());
                }

                StudentProfile profile = new StudentProfile(finished, interests.getText());
                RankedCourse recommendation = new RankedCourse(code, wantedTitle.isEmpty() ? null : targetCourse.getTitle(), matchedOn);
                new CoursePathView(profile, recommendation, () -> window.setScene(testScene)).start(window);
            } catch (RuntimeException ex) {
                new Alert(Alert.AlertType.ERROR, ex.getMessage()).showAndWait();
            }
        });

        VBox fields = new VBox(9,
                new Label("Test scenario"), scenarios,
                new Label("Target course code"), targetCode,
                new Label("Target course title (optional)"), targetTitle,
                new Label("Completed courses and grades"), completed, help,
                new Label("Student interests"), interests,
                new Label("AI matched-on tags (mock test data)"), tags);
        HBox controls = new HBox(open);
        controls.setAlignment(Pos.CENTER_RIGHT);
        VBox root = new VBox(18, title, note, fields, controls);
        root.setPadding(new Insets(30));
        root.setStyle("-fx-background-color: white;");
        testScene = new Scene(root, 720, 740);
        window.setTitle("Course Path — Test Launcher");
        window.setScene(testScene);
        window.show();
    }

    private Course find(String code, String title) {
        List<Course> matches = coursesByCode.get(normalize(code));
        if (matches == null || matches.isEmpty()) return null;
        if (title == null || title.isBlank()) return matches.get(0);
        for (Course c : matches) {
            if (title.trim().equalsIgnoreCase(c.getTitle())) return c;
        }
        return null;
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase().replaceAll("\\s+", " ");
    }

    public static void main(String[] args) {
        launch(args);
    }
}