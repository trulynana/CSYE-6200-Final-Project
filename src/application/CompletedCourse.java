package application;

public class CompletedCourse {
    private final Course course;
    private final String grade;

    public CompletedCourse(Course course, String grade) {
        this.course = course;
        this.grade = grade;
    }

    public Course getCourse() {
        return course;
    }

    public String getGrade() {
        return grade;
    }

    @Override
    public String toString() {
        return course.getCode() + " (" + grade + ")";
    }
}