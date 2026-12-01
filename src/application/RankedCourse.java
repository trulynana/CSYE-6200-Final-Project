package application;

import java.util.ArrayList;
import java.util.List;

/** Represents a recommended course from the AI with the keywords explaining the match */
public class RankedCourse {

    // Field names match the JSON keys, so Gson can fill them in
    private String code;
    private List<String> matchedOn;

    /** Used by Gson when reading the JSON response. */
    public RankedCourse() {
    }

    public RankedCourse(String code, List<String> matchedOn) {
        this.code = code;
        this.matchedOn = (matchedOn == null) ? new ArrayList<>() : new ArrayList<>(matchedOn);
    }

    public String getCode() {
        return code;
    }

    public List<String> getMatchedOn() {
        return (matchedOn == null) ? List.of() : matchedOn;
    }

    @Override
    public String toString() {
        return code + " matched on " + getMatchedOn();
    }
}