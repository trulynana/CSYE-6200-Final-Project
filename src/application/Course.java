package application;

import java.util.ArrayList;
import java.util.List;

public class Course implements Comparable<Course> {

    private final String courseNumber;
    private final String title;
    private final String subject;
    private final double hours;
    private final List<String> campuses;
    private final String description;
    private final List<List<Prerequisite>> prerequisites;

    public Course(String courseNumber, String title, String subject, double hours,
                  List<String> campuses, String description, List<List<Prerequisite>> prerequisites) {
        this.courseNumber = courseNumber;
        this.title = title;
        this.subject = subject;
        this.hours = hours;
        this.campuses = new ArrayList<>(campuses);
        this.description = description;
        this.prerequisites = new ArrayList<>(prerequisites);
    }

    public String getCourseNumber() {
    	return this.courseNumber;
    }
    
    public String getTitle() {
    	return this.title;	
    }
    
    public String getSubject() {
    	return this.subject;
    }
    
    public double getHours() {
    	return this.hours;
    }
    
    public List<String> getCampuses() {
    	return this.campuses;
    }
    
    public String getDescription() {
    	return this.description;
    }
    
    public List<List<Prerequisite>> getPrerequisites() {
    	return this.prerequisites;
    }
    
    public String getCode() {
        return CourseReader.SUBJECT_CODES.get(this.subject) + " " + this.courseNumber;
    }

    @Override
    public String toString() {
        return CourseReader.SUBJECT_CODES.get(this.subject) + ' ' + this.courseNumber + " - " + this.title
        		+ " (" + this.hours + " hrs) campuses=" + this.campuses + " prerequisites=" + this.prerequisites;
    }
    
    @Override
    public int compareTo(Course other) {
        return this.getCode().compareTo(other.getCode());
    }
}
