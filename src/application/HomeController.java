package application;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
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

    @FXML
    private VBox courseRowsBox;  // the container that holds one row per completed course
    
    @FXML
    private TextArea interestsArea;
    
    @FXML
    private Button clearButton;
    
    @FXML
    private Button findButton;

    private List<Course> allCourses = List.of();  // holds every course in the catalog used for autocomplete (sorted by code)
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
            allCourses = getAllCoursesSorted(catalog);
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
    
    private List<Course> getAllCoursesSorted(Map<String, List<Course>> catalog) {
        List<Course> courses = new ArrayList<>();

        for (List<Course> departmentList : catalog.values()) {
            courses.addAll(departmentList);
        }

        Collections.sort(courses);
        return courses;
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
        List<CompletedCourse> completedCourses = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();

        // Validation check for all course rows
        for (Node node : courseRowsBox.getChildren()) {
            CourseRow row = (CourseRow) node;
            if (!row.hasInput()) {
                continue;  // ignore empty rows
            }

            Course course = row.getSelectedCourse();
            if (course == null) {
                problems.add("Pick \"" + row.getTypedText() + "\" from the suggestion list.");
            } else if (row.getGrade() == null) {
                problems.add("Choose a grade for " + course.getCode() + ".");
            } else if (!seenCodes.add(course.getCode())) {
                problems.add(course.getCode() + " is listed more than once.");
            } else {
            	completedCourses.add(new CompletedCourse(course, row.getGrade()));
            }
        }

        // Validation check for interest text field
        String interests = interestsArea.getText().trim();
        if (interests.isEmpty()) {
            problems.add("Tell us at least one interest.");
        }

        // Display warnings for problems
        if (!problems.isEmpty()) {
            showWarning("A few things to fix", String.join("\n", problems));
            return;
        }

        if (ranker == null) {
            showWarning("AI recommendations are unavailable",
                    "Check that GEMINI_API_KEY is set, then restart the app.");
            return;
        }

        StudentProfile profile = new StudentProfile(completedCourses, interests);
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

        // When the AI finishes successfully, this runs back on the UI thread,
        // which makes it safe to update the screen
        task.setOnSucceeded(e -> {
            setBusy(false);
            
            // Get the scene the find button is on
            Scene scene = findButton.getScene();
            loader = new FXMLLoader(getClass().getResource("CourseList.fxml"));
            
            try {
				root = loader.load();
			} catch (IOException e1) {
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
				e1.printStackTrace();
			}
        });
        
        // If the AI call throws an error, the button resets and the user sees a warning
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