package application;

import java.util.List;

/** HomeController only talks to this interface that ranks catalog courses for a student */
public interface CourseRanker {

    RankingResult rank(StudentProfile profile, List<Course> catalog);
}