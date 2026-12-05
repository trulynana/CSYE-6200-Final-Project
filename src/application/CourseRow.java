package application;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

public class CourseRow extends HBox {

    public static final List<String> GRADES = List.of("A", "A-", "B+", "B", "B-", "C+", "C", "C-", "F");
    private static final int MAX_SUGGESTIONS = 8;  // for the autocomplete display

    private final TextField courseField = new TextField();
    private final ComboBox<String> gradeBox = new ComboBox<>();
    private final Button removeButton = new Button("\u2715");
    private final ContextMenu suggestions = new ContextMenu();

    private final List<Course> catalog;
    private Course selectedCourse;

    private boolean settingText;  // is true while this class sets the field's text itself, so the listener ignores it

    public CourseRow(List<Course> catalog) {
        this.catalog = catalog;
        setSpacing(8);

        courseField.setPromptText("Type a course code or title");
        HBox.setHgrow(courseField, Priority.ALWAYS);

        gradeBox.getItems().addAll(GRADES);
        gradeBox.setPromptText("Grade");
        gradeBox.setPrefWidth(100);

        // Every time the user types, forget the old pick and refresh the suggestions.
        courseField.textProperty().addListener((obs, oldText, newText) -> {
            if (settingText) {
                return;
            }
            selectedCourse = null;
            updateSuggestions(newText);
        });

        getChildren().addAll(courseField, gradeBox, removeButton);
    }

    private void updateSuggestions(String text) {
        String query = text.trim().toLowerCase();
        suggestions.getItems().clear();

        if (query.isEmpty()) {
            suggestions.hide();
            return;
        }

        List<Course> matches = findMatches(query);

        if (matches.isEmpty()) {
            suggestions.hide();
            return;
        }

        for (Course c : matches) {
            MenuItem item = new MenuItem(c.getCode() + "    " + c.getTitle()
                                + "    (" + formatHours(c.getHours()) + ")");
            item.setOnAction(e -> select(c));
            suggestions.getItems().add(item);
        }

        MenuItem footer = new MenuItem("Showing " + matches.size()
                + (matches.size() == 1 ? " match" : " matches")
                + ". Use the arrow keys and Enter to pick one.");
        footer.setDisable(true);
        suggestions.getItems().addAll(new SeparatorMenuItem(), footer);

        if (!suggestions.isShowing()) {
            suggestions.show(courseField, Side.BOTTOM, 0, 0);
        }
    }
    
    private List<Course> findMatches(String query) {
        List<Course> matches = new ArrayList<>();
        for (Course c : catalog) {
            if (matchesQuery(c, query)) {
                matches.add(c);
            }
            
            if (matches.size() == MAX_SUGGESTIONS) {
                break;
            }
        }
        return matches;
    }

    /** Matches "info 5100", "INFO5100", "5100", or any part of the title */
    private static boolean matchesQuery(Course c, String query) {
        String code = c.getCode().toLowerCase().replace(" ", "");
        String title = c.getTitle().toLowerCase();
        return code.contains(query.replace(" ", "")) || title.contains(query);
    }

    private void select(Course c) {
        selectedCourse = c;

        settingText = true;
        courseField.setText(c.getCode() + ": " + c.getTitle());
        settingText = false;

        courseField.positionCaret(courseField.getText().length());
        suggestions.hide();
        gradeBox.requestFocus();
    }

    private static String formatHours(double hours) {
        String number = (hours == Math.floor(hours)) ? String.valueOf((int) hours) : String.valueOf(hours);
        return number + (hours == 1 ? " hour" : " hours");
    }

    public Course getSelectedCourse() {
        return selectedCourse;
    }

    public String getGrade() {
        return gradeBox.getValue();
    }

    public String getTypedText() {
        return courseField.getText().trim();
    }

    /** True if the user has typed anything or picked a grade in this row */
    public boolean hasInput() {
        return !getTypedText().isEmpty() || getGrade() != null;
    }

    public void focusCourseField() {
        courseField.requestFocus();
    }

    public Button getRemoveButton() {
        return removeButton;
    }
}