package application;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/** Controller for Home.fxml, where the student enters completed courses and interests */
public class HomeController {

    private static final Path[] CATALOG_FILES = {
            Path.of("csye_courses.csv"),
            Path.of("info_courses.csv"),
            Path.of("damg_courses.csv"),
            Path.of("tele_courses.csv")
    };

    @FXML private VBox courseRowsBox;
    @FXML private TextArea interestsArea;
    @FXML private Button clearButton;
    @FXML private Button findButton;

    private List<Course> allCourses = List.of();  // every course in the catalog, sorted by code, used for autocomplete

    private CourseRanker ranker;  // is null if the ranker couldn't be set up (e.g. a missing API key)
    
    // Nana's Implementation for Communication Between Scenes:
    private Parent root;
    FXMLLoader loader;
    ListController listController;
    
    
    

    @FXML
    private void initialize() {
        try {
            Map<String, List<Course>> catalog = new CourseReader().read(CATALOG_FILES);
            CourseReader.courseCatalog = catalog;
            allCourses = catalog.values().stream()
                                         .flatMap(List::stream)
                                         .sorted(Comparator.comparing(Course::getCode))
                                         .toList();
        } catch (IOException e) {
            showWarning("Couldn't load the course catalog",
                        "Check that the CSV files are in the project folder.\n\n" + e.getMessage());
        }

        try {
            ranker = new GeminiCourseRanker();
        } catch (IllegalStateException e) {
            showWarning("AI recommendations are unavailable", e.getMessage());
        }

        addRow();
    }

    @FXML
    private void onAddCourse() {
        addRow().focusCourseField();
    }

    @FXML
    private void onClear() {
        courseRowsBox.getChildren().clear();
        addRow();
        interestsArea.clear();
    }

    @FXML
    private void onFindCourses() {
        List<CompletedCourse> completed = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();

        for (Node node : courseRowsBox.getChildren()) {
            CourseRow row = (CourseRow) node;
            if (!row.hasInput()) {
                continue;  // ignore completely empty rows
            }

            Course course = row.getSelectedCourse();
            if (course == null) {
                problems.add("Pick \"" + row.getTypedText() + "\" from the suggestion list.");
            } else if (row.getGrade() == null) {
                problems.add("Choose a grade for " + course.getCode() + ".");
            } else if (!seenCodes.add(course.getCode())) {
                problems.add(course.getCode() + " is listed more than once.");
            } else {
                completed.add(new CompletedCourse(course, row.getGrade()));
            }
        }

        String interests = interestsArea.getText().trim();
        if (interests.isEmpty()) {
            problems.add("Tell us at least one interest.");
        }

        if (!problems.isEmpty()) {
            showWarning("A few things to fix", String.join("\n", problems));
            return;
        }

        if (ranker == null) {
            showWarning("AI recommendations are unavailable",
                    "Check that GEMINI_API_KEY is set, then restart the app.");
            return;
        }

        StudentProfile profile = new StudentProfile(completed, interests);
        findRecommendations(profile); 
    }

    /** Calls the AI on a background thread so the window doesn't freeze while waiting */
    private void findRecommendations(StudentProfile profile) {
        setBusy(true);

        Task<RankingResult> task = new Task<>() {
            @Override
            protected RankingResult call() {
                return ranker.rank(profile, allCourses);
            }
        };

        // These two run back on the JavaFX thread, so it's safe to update the UI here.
        task.setOnSucceeded(e -> {
            setBusy(false);
            
            // Get the scene the find button is on
            Scene scene = findButton.getScene();
            loader = new FXMLLoader(getClass().getResource("CourseList.fxml"));
            
            try {
				root = loader.load();
			} catch (IOException e1) {
				// TODO Auto-generated catch block
				e1.printStackTrace();
			}
            
            // retrieve listController instance 
             listController = loader.getController();
             
             // change the scene
             scene.setRoot(root);
            showResults(profile, task.getValue());
            try {
				listController.getSuggested(profile, task.getValue());
			} catch (IOException e1) {
				// TODO Auto-generated catch block
				e1.printStackTrace();
			}
            
            
        });
        task.setOnFailed(e -> {
            setBusy(false);
            Throwable error = task.getException();
            error.printStackTrace();
            showWarning("Couldn't get recommendations", error.getMessage());
        });

        Thread thread = new Thread(task);
        thread.setDaemon(true);  // don't keep the app running after the window closes
        thread.start();
        
    }

    private void showResults(StudentProfile profile, RankingResult result) {
        // TODO next step: open the results page instead of printing.
        System.out.println("Profile: " + profile);
        System.out.println("Tags: " + result.getTags());
        for (int i = 0; i < result.getRanked().size(); i++) {
            System.out.println((i + 1) + ". " + result.getRanked().get(i));
        }
        
    }

    private void setBusy(boolean busy) {
        findButton.setDisable(busy);
        clearButton.setDisable(busy);
        findButton.setText(busy ? "Finding courses..." : "Find courses");
    }

    private CourseRow addRow() {
        CourseRow row = new CourseRow(allCourses);
        row.getRemoveButton().setOnAction(e -> removeRow(row));
        courseRowsBox.getChildren().add(row);
        return row;
    }

    private void removeRow(CourseRow row) {
        courseRowsBox.getChildren().remove(row);
        if (courseRowsBox.getChildren().isEmpty()) {
            addRow();  // always keep at least one row on screen
        }
    }

    private static void showWarning(String header, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("SEIS Course Recommender");
        alert.setHeaderText(header);
        alert.setContentText(message);
        alert.show();
    }
}