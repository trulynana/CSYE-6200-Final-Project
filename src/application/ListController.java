package application;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javafx.fxml.FXML;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;

public class ListController extends CourseReader {

	@FXML
	public ListView<Course> myCoursesListView;
	

	public void onLoadCLicked() throws IOException {
		// Clear the View of Courses
		myCoursesListView.getItems().clear();
		

		// Read all CSV files
		Map<String, List<Course>> catalog = new CourseReader().read(
				Path.of("csye_courses.csv"),
				Path.of("info_courses.csv"), 
				Path.of("damg_courses.csv"), 
				Path.of("tele_courses.csv"));

		CourseReader.courseCatalog = catalog;

		// Add Courses to Course Catalog with "Fetch Courses" Button
		for (List<Course> courses : catalog.values()) {
			myCoursesListView.getItems().addAll(courses);

		}
		
		// For each ListCell, update the format
		myCoursesListView.setCellFactory(courseslv -> new ListCell<Course>() {


			@Override
			protected void updateItem(Course c, boolean empty) {
				super.updateItem(c, empty);
				if (empty || c == null) {
					setGraphic(null);
					return;
				}
				
					String code = CourseReader.SUBJECT_CODES.get(c.getSubject());
					setText(code + " " + c.getCourseNumber() + " - " + c.getTitle() + 
							"\n" + "Prereqs: " + c.getPrerequisites() + 
							"\n" + "Locations " + String.join(" · ", c.getCampuses()) + 
							"\n" + "Credits: " + c.getHours() + " credits");
				}
			

		});
	}

	// Click the Clear Button to Clear courses
	public void clearList() {
		myCoursesListView.getItems().clear();
	}

}
