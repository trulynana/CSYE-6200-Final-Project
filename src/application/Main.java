package application;
	
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.stage.Stage;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.text.Text;


public class Main extends Application {
	
	public static final int SCENE_WIDTH = 760;
	public static final int SCENE_HEIGHT = 600;

	@Override
	public void start(Stage primaryStage) {
		try {
			Parent root = FXMLLoader.load(getClass().getResource("Home.fxml"));
//			Parent root = FXMLLoader.load(getClass().getResource("CourseList.fxml"));
			
			Scene scene = new Scene(root, SCENE_WIDTH, SCENE_HEIGHT);
			
			primaryStage.setTitle("SEIS Course Recommender");
			primaryStage.setScene(scene);
			primaryStage.show();
		} catch(Exception e) {
			e.printStackTrace();
		}
	}
	
	public static void main(String[] args) {
		launch(args);
	}
}
