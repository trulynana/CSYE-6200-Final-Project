package application;

import java.util.List;

/** HomeController only talks to this interface that ranks catalog courses for a student
 	Created this interface so the adoption of a new AI model (e.g. Claude, OpenAI, etc.) is simpler
 */
public interface CourseRanker {

    RankingResult rank(StudentProfile profile, List<Course> catalog);
}