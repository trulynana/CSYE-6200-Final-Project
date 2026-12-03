package application;

import java.util.ArrayList;
import java.util.List;

/** What the AI returns: interest tags plus the ranked courses (index 0 = most relevant) */
public class RankingResult {

    // Field names match the JSON keys, so Gson can fill them in.
    private List<String> tags;
    private List<RankedCourse> ranked;

    /** Used by Gson when reading the JSON response. */
    public RankingResult() {
    }

    public RankingResult(List<String> tags, List<RankedCourse> ranked) {
        this.tags = (tags == null) ? new ArrayList<>() : new ArrayList<>(tags);
        this.ranked = (ranked == null) ? new ArrayList<>() : new ArrayList<>(ranked);
    }

    /** The student's interests summarized as short tags (e.g. "machine learning") */
    public List<String> getTags() {
        return (tags == null) ? List.of() : tags;
    }

    public List<RankedCourse> getRanked() {
        return (ranked == null) ? List.of() : ranked;
    }

    @Override
    public String toString() {
        return "tags=" + getTags() + ", ranked=" + getRanked();
    }
}