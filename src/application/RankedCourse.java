package application;

import java.util.List;

public class RankedCourse {

    private String code;
    private String title;
    private List<String> matchedOn;

    public RankedCourse(String code, List<String> matchedOn) {
        this(code, null, matchedOn);
    }

    public RankedCourse(String code, String title, List<String> matchedOn) {
        this.code = code;
        this.title = title;
        this.matchedOn = (matchedOn == null) ? List.of() : matchedOn;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public List<String> getMatchedOn() {
        return (matchedOn == null) ? List.of() : matchedOn;
    }

    @Override
    public String toString() {
        return code + (title == null ? "" : " (" + title + ")") + " matched on " + getMatchedOn();
    }
}