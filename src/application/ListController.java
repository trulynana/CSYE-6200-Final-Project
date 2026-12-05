package application;

import java.io.IOException;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class ListController {

	@FXML
	private ListView<RankedCourse> myCoursesListView;

	@FXML
	private HBox interestsRow;

	@FXML
	private Button btnEditProfile;

	@FXML
	Label coursesCompleted;

	StudentProfile profile;
	RankingResult myResult;
	Course courseInfo;

	private Parent root;
	FXMLLoader loader;
	HomeController homeController;

	
	// Go Back to the Home Page
	@FXML
	private void backToProfile() throws IOException {
		Scene scene = btnEditProfile.getScene();
		loader = new FXMLLoader(getClass().getResource("Home.fxml"));
		root = loader.load();
		homeController = loader.getController();
		scene.setRoot(root);
	}

	// Create a cell factory with the new ListCell 
	// Structure the ListCell with the RankedCourse type for the Course List
	@FXML
	private void initialize() {

		myCoursesListView.setCellFactory(courses -> new ListCell<RankedCourse>() {
			private Label courseCode = new Label();
			// Title tells special topics apart (several courses share INFO 7375, etc.)
			private Label courseTitle = new Label();
			private Label matches = new Label();
			private VBox courseCell = new VBox();
			private HBox buttonBox = new HBox();
			
			// Button to View Path of Needed Classes
			private Button btnViewPath = new Button("View Path");

			    {
				btnViewPath.setOnAction(event -> {
					RankedCourse selected = getItem();

					if (selected == null || profile == null) {
						return;
					}

					Stage stage = (Stage) btnViewPath.getScene().getWindow();

					Scene resultsScene = stage.getScene();

					CoursePathView pathPage = new CoursePathView(profile, selected, () -> stage.setScene(resultsScene));

					pathPage.start(stage);
				});

				courseTitle.setWrapText(true);
				buttonBox.getChildren().addAll(btnViewPath);
				courseCell.getChildren().addAll(courseCode, courseTitle, matches, btnViewPath);
				courseCell.setPadding(new Insets(10, 10, 10, 10));
			}

			// When called, update each list cell with the recommended course
			@Override
			protected void updateItem(RankedCourse course, boolean empty) {
				super.updateItem(course, empty);
				if (empty || course == null) {
					setGraphic(null);
					return;
				} else {
					courseCode.setText(course.getCode());
					String title = course.getTitle();
					courseTitle.setText(title == null ? "" : title);
					courseTitle.setVisible(title != null);
					courseTitle.setManaged(title != null);
					matches.setText("Matched on: " + String.join(", ", course.getMatchedOn()));
					setGraphic(courseCell);
				}
			}

		});

	}

	// return the ranked results into the CourseList
	protected void getSuggested(StudentProfile myProfile, RankingResult myResults) throws IOException {
		this.profile = myProfile;
		// Make sure HBox is cleared
		interestsRow.getChildren().clear();

		if (myProfile.getCompletedCourses().size() < 2) {
			coursesCompleted.setText("1 Course Completed");
		} else {
			coursesCompleted.setText(myProfile.getCompletedCourses().size() + " Courses Completed");
		}

		for (String myTag : myResults.getTags()) {
			Label interest = new Label(myTag);
			interestsRow.getChildren().add(interest);
		}

		for (RankedCourse rankings : myResults.getRanked()) {
			myCoursesListView.getItems().addAll(rankings);

		}

	}

}