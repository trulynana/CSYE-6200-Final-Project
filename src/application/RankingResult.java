package application;

import java.util.ArrayList;
import java.util.List;

/** What the AI returns: interest tags plus the ranked courses (index 0 = most relevant)
    Used by Gson when reading the JSON response
*/
public class RankingResult {

    private List<String> tags;
    private List<RankedCourse> ranked;

    public RankingResult() {
    }

    public RankingResult(List<String> tags, List<RankedCourse> ranked) {
        this.tags = (tags == null) ? new ArrayList<>() : new ArrayList<>(tags);
        this.ranked = (ranked == null) ? new ArrayList<>() : new ArrayList<>(ranked);
    }

    public List<String> getTags() {
        return (this.tags == null) ? List.of() : this.tags;
    }

    public List<RankedCourse> getRanked() {
        return (this.ranked == null) ? List.of() : this.ranked;
    }

    @Override
    public String toString() {
        return "tags=" + getTags() + ", ranked=" + getRanked();
    }
}