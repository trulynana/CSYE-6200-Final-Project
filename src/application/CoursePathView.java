package application;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

public class CoursePathView extends Application {

	private static final String DARK = "#111827";
	private static final String GRAY = "#6B7280";

	// Standalone preview uses INFO 7390; integrated use receives Nana's selection.
	private String selectedCourseNumber = "INFO 7390";
	private String selectedTitle;
	private StudentProfile studentProfile;
	private RankedCourse rankedCourse;
	private Runnable onBack;
	private final Map<String, String> completedCourses = new HashMap<>();
	private final Set<String> completedExact = new HashSet<>();
	private final Map<String, List<Course>> courseIndex = new HashMap<>();
	private final Set<String> missingPrerequisites = new LinkedHashSet<>();

	private Map<String, List<Course>> courseCatalog;

	private static class PathStep {
		Course course;
		String requiredGrade;

		PathStep(Course course, String requiredGrade) {
			this.course = course;
			this.requiredGrade = requiredGrade;
		}
	}

	public CoursePathView() {
	}

	public CoursePathView(String courseNumber) {
		this(courseNumber, null);
	}

	public CoursePathView(String courseNumber, String title) {
		this.selectedCourseNumber = courseNumber;
		this.selectedTitle = title;
	}

	/** Use this constructor when Nana opens the page from Course List. */
	public CoursePathView(StudentProfile profile, RankedCourse selection) {
		this(profile, selection, null);
	}

	/** Optional back callback should restore Nana's existing results scene. */
	public CoursePathView(StudentProfile profile, RankedCourse selection, Runnable backAction) {
		if (profile == null || selection == null || selection.getCode() == null || selection.getCode().isBlank()) {
			throw new IllegalArgumentException("Student profile and selected course are required.");
		}
		this.studentProfile = profile;
		this.rankedCourse = selection;
		this.selectedCourseNumber = selection.getCode();
		this.selectedTitle = selection.getTitle();
		this.onBack = backAction;
	}

	@Override
	public void start(Stage stage) {
		completedCourses.clear();
		completedExact.clear();
		if (studentProfile == null) {
			// Standalone preview only. Real values come from StudentProfile.
			completedCourses.put("INFO 5100", "A");
		} else {
			for (CompletedCourse item : studentProfile.getCompletedCourses()) {
				if (item != null && item.getCourse() != null && item.getGrade() != null) {
					Course done = item.getCourse();
					String doneCode = normalizeCode(done.getCode());
					// Keep the better grade when the same code was taken more than once.
					completedCourses.merge(doneCode, item.getGrade(),
							(oldGrade, newGrade) -> gradeValue(newGrade) > gradeValue(oldGrade) ? newGrade : oldGrade);
					completedExact.add(exactKey(doneCode, done.getTitle()));
				}
			}
		}

		try {
			loadCourseData();
		} catch (IOException | RuntimeException ex) {
			showMessage("Could not read course data", ex.getMessage());
			return;
		}

		Course target = findCourse(selectedCourseNumber, selectedTitle);
		if (target == null) {
			showMessage("Course not found", "Cannot find " + selectedCourseNumber + " in the course catalog.");
			return;
		}
		String targetCode = fullNumber(target);
		boolean exactMatch = selectedTitle != null && selectedTitle.trim().equalsIgnoreCase(target.getTitle());
		boolean alreadyTakenExact = completedExact.contains(exactKey(targetCode, target.getTitle()));
		boolean tookOtherTopic = !alreadyTakenExact && completedCourses.containsKey(targetCode)
				&& sharesNumber(targetCode);

		missingPrerequisites.clear();
		checkMissingPrerequisites(target, new HashSet<>());
		List<PathStep> path = buildCoursePath(target);
		boolean eligible = prerequisitesSatisfied(target);

		// NEU-inspired colors, simple text-only header
		Label school = simpleText("Northeastern University", 19, "white", true);
		Label appName = simpleText("SEIS Course Recommender", 23, "white", true);
		Region divider = new Region();
		divider.setPrefSize(1, 37);
		divider.setMinWidth(1);
		divider.setStyle("-fx-background-color: rgba(255,255,255,0.65);");
		HBox header = new HBox(26, school, divider, appName);
		header.setAlignment(Pos.CENTER_LEFT);
		header.setPadding(new Insets(19, 28, 19, 28));
		header.setStyle("-fx-background-color: #A50020;");

		// The sidebar has just one item, not a complete second navigation system
		Label sideLabel = simpleText("Result", 14, "white", true);
		sideLabel.setPadding(new Insets(13, 15, 13, 15));
		sideLabel.setMaxWidth(Double.MAX_VALUE);
		sideLabel.setStyle("-fx-background-color: #A50020; -fx-background-radius: 9;"
				+ "-fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold;");
		VBox sidebar = new VBox(sideLabel);
		sidebar.setPadding(new Insets(40, 12, 12, 12));
		sidebar.setPrefWidth(178);
		sidebar.setMinWidth(178);
		sidebar.setStyle("-fx-background-color: #101010;");

		Button back = new Button("← Back to Results");
		back.setStyle("-fx-background-color: transparent; -fx-text-fill: #A50020;"
				+ "-fx-font-size: 14px; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 0;");
		back.setOnAction(e -> {
			if (onBack != null)
				onBack.run();
			else
				showMessage("Back to Results", "The Course List navigation will be connected by Nana.");
		});

		HBox titleLine = new HBox(simpleText("Course Path", 29, DARK, true));
		titleLine.setAlignment(Pos.CENTER_LEFT);
		Label subtitle = simpleText("Your path to the selected course based on your completed courses.", 13, GRAY,
				false);
		subtitle.setWrapText(true);
		VBox intro = new VBox(12, back, titleLine, subtitle);
		intro.setPadding(new Insets(0, 0, 12, 0));

		// Circular campus photo at the top-right: supplied PNG in project-root assets/neu-campus-circle.png.
		HBox introRow = new HBox(20, intro);
		introRow.setAlignment(Pos.CENTER_LEFT);
		HBox.setHgrow(intro, Priority.ALWAYS);
		Path photoPath = Path.of("assets", "neu-campus-circle.png");
		if (Files.isRegularFile(photoPath)) {
			ImageView campusPhoto = new ImageView(new Image(photoPath.toUri().toString()));
			campusPhoto.setFitWidth(112);
			campusPhoto.setFitHeight(112);
			campusPhoto.setPreserveRatio(false);
			campusPhoto.setClip(new Circle(56, 56, 56));
			introRow.getChildren().add(campusPhoto);
		}

		// Left panel: actual course, credits, eligibility and prerequisite rule.
		Label code = simpleText(targetCode, 26, DARK, true);
		Label courseTitle = simpleText(target.getTitle(), 14, DARK, false);
		courseTitle.setWrapText(true);
		Label credits = simpleText(formatCredits(target.getHours()), 12, "#991B1B", true);
		credits.setStyle(simplePill("#FCE7EA", "#991B1B"));
		HBox courseTop = new HBox(10, code, simpleGrow(), credits);
		courseTop.setAlignment(Pos.CENTER_LEFT);
		VBox selected = new VBox(7, courseTop, courseTitle);
		selected.setPadding(new Insets(18));
		selected.setStyle("-fx-background-color: #FCEBED; -fx-background-radius: 10;");

		Label eligibilityTitle = simpleText("Eligibility", 16, DARK, true);
		Label status = simpleText(eligible ? "Eligible" : "Not eligible yet", 12, eligible ? "#166534" : "#A50020",
				true);
		status.setStyle(simplePill(eligible ? "#DCFCE7" : "#FCE7EA", eligible ? "#166534" : "#A50020"));
		HBox eligibilityRow = new HBox(12, eligibilityTitle, simpleGrow(), status);
		eligibilityRow.setAlignment(Pos.CENTER_LEFT);

		String message;
		int remaining = countRemaining(path, target);
		if (alreadyTakenExact) {
			message = "You have already completed this course.";
		} else if (eligible) {
			message = "You meet the listed prerequisites for this course.";
		} else if (remaining == 1 && path.size() >= 2) {
			String next = fullNumber(path.get(path.size() - 2).course);
			message = "You're 1 course away. Take " + next + " first, then this course.";
		} else {
			message = "Complete the required courses in the path below before taking this course.";
		}
		if (tookOtherTopic) {
			message += " You already took a different " + targetCode
					+ " topic. Special topics can be repeated for credit when the title differs.";
		}
		Label description = simpleText(message, 13, "#475569", false);
		description.setWrapText(true);

		Label ruleHeading = simpleText("Prerequisite rule", 12, "#475569", true);
		Label rule = simpleText(formatPrerequisites(target), 12, "#475569", false);
		rule.setWrapText(true);
		VBox left = new VBox(17, selected, new Separator(), eligibilityRow, description, new Separator(), ruleHeading,
				rule);
		left.setPadding(new Insets(18));
		left.setMinWidth(270);
		left.setPrefWidth(340);
		left.setStyle(simplePanel());

		// Right panel: vertically stacked path, sized by VBox
		Label pathHeading = simpleText("Your path", 18, DARK, true);
		VBox steps = new VBox(12);
		for (int i = 0; i < path.size(); i++) {
			PathStep step = path.get(i);
			boolean goal = i == path.size() - 1;
			String stepCode = fullNumber(step.course);
			boolean done = !goal && hasRequiredGrade(stepCode, step.requiredGrade);
			String bg = goal ? "#F1F3F6" : done ? "#EAF8EF" : "#FCEBED";
			String statusText = goal ? "Your goal"
					: done ? "Completed (" + completedCourses.get(stepCode) + ")" : "Take next";
			String ink = goal ? "#475569" : done ? "#166534" : "#A50020";
			String pillBg = goal ? "#E2E8F0" : done ? "#D1F4DC" : "#FAD8DF";
			Label marker = simpleText("●", 18, goal ? "#9CA3AF" : done ? "#16A34A" : "#B91C1C", true);
			marker.setMinWidth(28);
			marker.setAlignment(Pos.CENTER);
			Label courseCode = simpleText(stepCode, 15, DARK, true);
			Label name = simpleText(step.course.getTitle(), 12, "#374151", false);
			name.setWrapText(true);
			VBox nameBox = new VBox(4, courseCode, name);
			// Information below comes from the catalog and the selected student/AI data.
			if (goal) {
				List<String> tags = rankedCourse == null
						? (studentProfile == null && "INFO 7390".equals(normalizeCode(selectedCourseNumber))
								? List.of("machine learning", "models", "data")
								: List.of())
						: rankedCourse.getMatchedOn();
				if (!tags.isEmpty()) {
					Label matched = simpleText("Matched on: " + String.join(", ", tags), 11, GRAY, false);
					matched.setWrapText(true);
					nameBox.getChildren().add(matched);
				}
			} else if (done) {
				String nextCourse = i + 1 < path.size() ? fullNumber(path.get(i + 1).course) : fullNumber(target);
				Label note = simpleText("Needed for " + nextCourse, 11, GRAY, false);
				nameBox.getChildren().add(note);
			} else {
				String req = formatPrerequisites(step.course);
				Label requirement = simpleText(
						"Prerequisite: " + req + ". "
								+ (prerequisitesSatisfied(step.course) ? "You meet this."
										: "Requirements not yet met."),
						11, prerequisitesSatisfied(step.course) ? "#166534" : "#991B1B", false);
				requirement.setWrapText(true);
				nameBox.getChildren().add(requirement);
				nameBox.getChildren().add(simpleText(formatCredits(step.course.getHours()), 11, GRAY, false));
			}
			HBox.setHgrow(nameBox, Priority.ALWAYS);
			Label stepStatus = simpleText(statusText, 11, ink, true);
			stepStatus.setStyle(simplePill(pillBg, ink));
			HBox rowContent = new HBox(12, nameBox, stepStatus);
			rowContent.setAlignment(Pos.CENTER_LEFT);
			rowContent.setPadding(new Insets(14));
			rowContent.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 9;");
			HBox row = new HBox(10, marker, rowContent);
			row.setAlignment(Pos.CENTER_LEFT);
			HBox.setHgrow(rowContent, Priority.ALWAYS);
			rowContent.setMaxWidth(Double.MAX_VALUE);
			steps.getChildren().add(row);
		}

		VBox right = new VBox(20, pathHeading, steps);
		right.setPadding(new Insets(18));
		right.setMinWidth(380);
		right.setStyle(simplePanel());
		HBox.setHgrow(right, Priority.ALWAYS);
		HBox columns = new HBox(16, left, right);
		columns.setAlignment(Pos.TOP_LEFT);

		VBox body = new VBox(18, introRow, columns);
		if (!missingPrerequisites.isEmpty()) {
			Label warning = simpleText("Course data missing: " + String.join(", ", missingPrerequisites)
					+ ". Please check the official catalog.", 12, "#92400E", false);
			warning.setWrapText(true);
			body.getChildren().add(warning);
		}
		// Only warn when the number is shared AND we couldn't tell which topic was meant.
		if (sharesNumber(selectedCourseNumber) && !exactMatch) {
			Label warning = simpleText("Several special-topics courses share " + targetCode
					+ ". Showing the first catalog entry; check the title against the official catalog.", 12,
					"#92400E", false);
			warning.setWrapText(true);
			body.getChildren().add(warning);
		}
		Label footnote = simpleText(
				"Planning aid only. Confirm prerequisites and course availability with the official catalog or an advisor.",
				11, GRAY, false);
		footnote.setWrapText(true);
		body.getChildren().add(footnote);
		body.setPadding(new Insets(25));
		body.setStyle("-fx-background-color: #FAFAFB;");

		ScrollPane scroller = new ScrollPane(body);
		scroller.setFitToWidth(true);
		scroller.setStyle("-fx-background-color: #FAFAFB; -fx-background: #FAFAFB;");
		BorderPane content = new BorderPane();
		content.setLeft(sidebar);
		content.setCenter(scroller);
		BorderPane root = new BorderPane();
		root.setTop(header);
		root.setCenter(content);

		stage.setTitle("SEIS Course Recommender - Course Path");
		stage.setScene(new Scene(root, 1110, 720));
		stage.show();
	}

	private Label simpleText(String text, int size, String color, boolean bold) {
		Label label = new Label(text);
		label.setStyle("-fx-font-family: Arial; -fx-font-size: " + size + "px; -fx-text-fill: " + color + ";"
				+ (bold ? "-fx-font-weight: bold;" : ""));
		return label;
	}

	private Region simpleGrow() {
		Region spacer = new Region();
		HBox.setHgrow(spacer, Priority.ALWAYS);
		return spacer;
	}

	private String simplePill(String background, String foreground) {
		return "-fx-background-color: " + background + "; -fx-text-fill: " + foreground
				+ "; -fx-background-radius: 20; -fx-padding: 6 10; -fx-font-size: 11px; -fx-font-weight: bold;";
	}

	private String simplePanel() {
		return "-fx-background-color: white; -fx-background-radius: 13;"
				+ " -fx-border-color: #E5E7EB; -fx-border-radius: 13; -fx-border-width: 1;";
	}

	// ================= CSV DATA =================

	private void loadCourseData() throws IOException {

		// Reuse the catalog HomeController already loaded; read the CSVs only
		// when running standalone (e.g. from CoursePathTestLauncher).
		courseCatalog = CourseReader.courseCatalog;

		if (courseCatalog == null || courseCatalog.isEmpty()) {
			CourseReader reader = new CourseReader();

			List<Path> csvPaths = new ArrayList<>();
			for (String filename : List.of("csye_courses.csv", "info_courses.csv", "damg_courses.csv",
					"tele_courses.csv")) {
				Path path = Path.of(filename);
				if (Files.exists(path)) {
					csvPaths.add(path);
				}
			}
			if (csvPaths.isEmpty()) {
				throw new IOException("No course CSV files found in the project working directory.");
			}
			courseCatalog = reader.read(csvPaths.toArray(new Path[0]));
		}

		courseIndex.clear();

		for (Map.Entry<String, List<Course>> entry : courseCatalog.entrySet()) {

			String subjectCode = entry.getKey();

			if (subjectCode == null) {
				continue;
			}

			for (Course course : entry.getValue()) {
				String key = subjectCode + " " + course.getCourseNumber();

				String normalizedKey = normalizeCode(key);
				courseIndex.computeIfAbsent(normalizedKey, k -> new ArrayList<>()).add(course);
			}
		}
	}

	/**
	 * Collects unresolved references without treating them as completed courses.
	 */
	private void checkMissingPrerequisites(Course course, Set<String> visited) {
		if (!visited.add(fullNumber(course)))
			return;
		List<List<Prerequisite>> groups = course.getPrerequisites();
		if (groups == null)
			return;
		for (List<Prerequisite> group : groups) {
			for (Prerequisite requirement : group) {
				String code = normalizeCode(requirement.getCourseNumber());
				Course required = findCourse(code);
				if (required == null && !hasRequiredGrade(code, requirement.getMinGrade())) {
					missingPrerequisites.add(code);
				} else if (required != null) {
					checkMissingPrerequisites(required, visited);
				}
			}
		}
	}

	/**
	 * Any course with this code. Used for prerequisite references, which name only a
	 * code; when the code is a shared special-topics number, the first entry is used.
	 */
	private Course findCourse(String courseNumber) {
		if (courseNumber == null) {
			return null;
		}

		List<Course> matches = courseIndex.get(normalizeCode(courseNumber));
		return (matches == null || matches.isEmpty()) ? null : matches.get(0);
	}

	/** The exact course when a title is known; falls back to the first entry with that code. */
	private Course findCourse(String courseNumber, String title) {
		if (courseNumber == null) {
			return null;
		}

		List<Course> matches = courseIndex.get(normalizeCode(courseNumber));
		if (matches == null || matches.isEmpty()) {
			return null;
		}
		if (title != null && !title.isBlank()) {
			for (Course course : matches) {
				if (title.trim().equalsIgnoreCase(course.getTitle())) {
					return course;
				}
			}
		}
		return matches.get(0);
	}

	/** True when more than one catalog course uses this code (a special topic). */
	private boolean sharesNumber(String courseNumber) {
		List<Course> matches = courseIndex.get(normalizeCode(courseNumber));
		return matches != null && matches.size() > 1;
	}

	/** Identifies one exact course: code plus title. */
	private String exactKey(String code, String title) {
		return normalizeCode(code) + "|" + (title == null ? "" : title.trim().toUpperCase());
	}

	private String fullNumber(Course course) {
		String subjectCode = CourseReader.SUBJECT_CODES.get(course.getSubject());
		if (subjectCode == null || subjectCode.isBlank()) {
			return normalizeCode(course.getCode());
		}
		return normalizeCode(subjectCode + " " + course.getCourseNumber());
	}

	private String normalizeCode(String code) {
		if (code == null)
			return "";
		return code.trim().toUpperCase().replaceAll("\\s+", " ");
	}

	// ================= PREREQUISITE LOGIC =================

	private boolean hasRequiredGrade(String courseNumber, String requiredGrade) {

		String actual = completedCourses.get(normalizeCode(courseNumber));

		if (actual == null) {
			return false;
		}

		return gradeValue(actual) > 0 && gradeValue(actual) >= gradeValue(requiredGrade);
	}

	private int gradeValue(String grade) {

		if (grade == null || grade.isBlank()) {
			return 0;
		}

		switch (grade.trim().toUpperCase()) {
		case "A+":
			return 12;
		case "A":
			return 11;
		case "A-":
			return 10;
		case "B+":
			return 9;
		case "B":
			return 8;
		case "B-":
			return 7;
		case "C+":
			return 6;
		case "C":
			return 5;
		case "C-":
			return 4;
		case "D+":
			return 3;
		case "D":
			return 2;
		case "D-":
			return 1;
		default:
			return 0;
		}
	}

	private boolean prerequisitesSatisfied(Course course) {

		List<List<Prerequisite>> options = course.getPrerequisites();

		if (options == null || options.isEmpty()) {
			return true;
		}

		// Outer list = OR, inner list = AND.
		for (List<Prerequisite> group : options) {

			boolean groupSatisfied = true;

			for (Prerequisite prerequisite : group) {
				if (!hasRequiredGrade(prerequisite.getCourseNumber(), prerequisite.getMinGrade())) {

					groupSatisfied = false;
					break;
				}
			}

			if (groupSatisfied) {
				return true;
			}
		}

		return false;
	}

	private String formatPrerequisites(Course course) {

		List<List<Prerequisite>> options = course.getPrerequisites();

		if (options == null || options.isEmpty()) {
			return "No prerequisites required";
		}

		List<String> orParts = new ArrayList<>();

		for (List<Prerequisite> group : options) {

			List<String> andParts = new ArrayList<>();

			for (Prerequisite prerequisite : group) {
				andParts.add(prerequisite.getCourseNumber() + " with a minimum grade of " + prerequisite.getMinGrade());
			}

			String text = String.join(" AND ", andParts);

			if (group.size() > 1) {
				text = "(" + text + ")";
			}

			orParts.add(text);
		}

		return String.join(" OR ", orParts);
	}

	// ================= COURSE PATH =================

	private List<PathStep> buildCoursePath(Course target) {

		LinkedHashMap<String, PathStep> steps = new LinkedHashMap<>();

		collectPath(target, "", steps, new HashSet<>(), true);

		return new ArrayList<>(steps.values());
	}

	private void collectPath(Course course, String requiredGrade, LinkedHashMap<String, PathStep> steps,
			Set<String> visiting, boolean isTarget) {

		String code = fullNumber(course);

		if (!visiting.add(code)) {
			return;
		}

		if (isTarget || !hasRequiredGrade(code, requiredGrade)) {

			List<Prerequisite> bestGroup = chooseBestGroup(course, new HashSet<>(visiting));

			if (bestGroup != null) {

				for (Prerequisite prerequisite : bestGroup) {

					Course needed = findCourse(prerequisite.getCourseNumber());

					if (needed != null) {
						collectPath(needed, prerequisite.getMinGrade(), steps, visiting, false);
					}
				}
			}
		}

		steps.putIfAbsent(code, new PathStep(course, requiredGrade));

		visiting.remove(code);
	}

	private List<Prerequisite> chooseBestGroup(Course course, Set<String> visiting) {

		List<List<Prerequisite>> options = course.getPrerequisites();

		if (options == null || options.isEmpty()) {
			return null;
		}

		List<Prerequisite> best = null;
		int bestCost = Integer.MAX_VALUE;

		for (List<Prerequisite> group : options) {

			int cost = 0;

			for (Prerequisite prerequisite : group) {

				String number = prerequisite.getCourseNumber();

				if (hasRequiredGrade(number, prerequisite.getMinGrade())) {
					continue;
				}

				Course needed = findCourse(number);

				if (needed == null) {
					cost += 100;
				} else {
					cost += estimateCost(needed, prerequisite.getMinGrade(), new HashSet<>(visiting));
				}
			}

			if (cost < bestCost) {
				bestCost = cost;
				best = group;
			}
		}

		return best;
	}

	private int estimateCost(Course course, String requiredGrade, Set<String> visiting) {

		String code = fullNumber(course);

		if (hasRequiredGrade(code, requiredGrade)) {
			return 0;
		}

		if (!visiting.add(code)) {
			return 100;
		}

		List<Prerequisite> best = chooseBestGroup(course, visiting);

		int cost = 1;

		if (best != null) {
			for (Prerequisite prerequisite : best) {

				Course needed = findCourse(prerequisite.getCourseNumber());

				if (hasRequiredGrade(prerequisite.getCourseNumber(), prerequisite.getMinGrade())) {
					continue;
				}

				if (needed == null) {
					cost += 100;
				} else {
					cost += estimateCost(needed, prerequisite.getMinGrade(), new HashSet<>(visiting));
				}
			}
		}

		return cost;
	}

	private int countRemaining(List<PathStep> path, Course target) {

		int count = 0;

		for (PathStep step : path) {

			if (fullNumber(step.course).equals(fullNumber(target))) {
				continue;
			}

			if (!hasRequiredGrade(fullNumber(step.course), step.requiredGrade)) {
				count++;
			}
		}

		return count;
	}

	private String formatCredits(double hours) {
		if (hours == Math.floor(hours))
			return (int) hours + " credits";
		return hours + " credits";
	}

	private void showMessage(String title, String message) {
		Alert alert = new Alert(Alert.AlertType.INFORMATION);
		alert.setTitle(title);
		alert.setHeaderText(title);
		alert.setContentText(message);
		alert.showAndWait();
	}

	public static void main(String[] args) {
		launch(args);
	}
}