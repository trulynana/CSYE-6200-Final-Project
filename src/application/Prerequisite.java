package application;

public class Prerequisite {
    private final String courseNumber;
    private final String minGrade;

    public Prerequisite(String courseNumber, String minGrade) {
        this.courseNumber = courseNumber;
        this.minGrade = minGrade;
    }

    public String getCourseNumber() {
    	return this.courseNumber;
    }
    
    public String getMinGrade() {
    	return this.minGrade;	
    }

    @Override
    public String toString() {
        return this.courseNumber + ": " + this.minGrade;
    }
}