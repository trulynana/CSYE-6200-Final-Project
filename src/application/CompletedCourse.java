package application;

public class CompletedCourse {
    private final Course course;
    private final String grade;

    public CompletedCourse(Course course, String grade) {
        this.course = course;
        this.grade = grade;
    }

    public Course getCourse() {
        return this.course;
    }

    public String getGrade() {
        return this.grade;
    }

    @Override
    public String toString() {
        return course.getCode() + " (" + this.grade + ")";
    }
}