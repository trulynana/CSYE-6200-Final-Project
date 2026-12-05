package application;

import java.util.ArrayList;
import java.util.List;

public class RankedCourse {

    private String code;
    private List<String> matchedOn;

    public RankedCourse() {
    }

    public RankedCourse(String code, List<String> matchedOn) {
        this.code = code;
        this.matchedOn = (matchedOn == null) ? new ArrayList<>() : new ArrayList<>(matchedOn);
    }

    public String getCode() {
        return this.code;
    }

    public List<String> getMatchedOn() {
        return (this.matchedOn == null) ? List.of() : this.matchedOn;
    }

    @Override
    public String toString() {
        return this.code + " matched on " + getMatchedOn();
    }
}