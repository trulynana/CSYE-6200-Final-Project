package application;

import java.util.List;

/** Keep track of everything the student entered on the Home Page */
public class StudentProfile {
    private final List<CompletedCourse> completedCourses;
    private final String interests;

    public StudentProfile(List<CompletedCourse> completedCourses, String interests) {
        this.completedCourses = List.copyOf(completedCourses);  // can't be changed later
        this.interests = interests;
    }

    public List<CompletedCourse> getCompletedCourses() {
        return this.completedCourses;
    }

    public String getInterests() {
        return this.interests;
    }

    @Override
    public String toString() {
        return "completed=" + this.completedCourses + ", interests=" + this.interests;
    }
}