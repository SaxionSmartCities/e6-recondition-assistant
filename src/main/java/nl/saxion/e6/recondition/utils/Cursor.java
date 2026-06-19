package nl.saxion.e6.recondition.utils;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Generic cursor class for data retrieval.
 *
 * @author Jaap Reitsma
 *
 */
public class Cursor {
    public static final Cursor COUNTING_CURSOR = new Cursor(0, 0);
    public static final int MAX_RESULTS = 1000;

    @Min(0)
    @Max(MAX_RESULTS)
    private Integer maxResults = MAX_RESULTS;

    @Min(0)
    private Integer offset = 0;

    public Cursor() {
        // Constructor
    }

    public Cursor(Integer aMaxResult, Integer anOffset) {
        this.maxResults = aMaxResult;
        this.offset = anOffset;
    }

    public final void validate(Integer defaultMaxResults, Integer defaultOffset) {
        if (maxResults == null) {
            maxResults = defaultMaxResults;
        }
        if (offset == null) {
            offset = defaultOffset;
        }
    }

    public Integer getMaxResults() {
        return maxResults;
    }

    public Integer getOffset() {
        return offset;
    }

    public boolean isCountingQuery() {
        return maxResults == 0;
    }

    public void next() {
        this.offset += this.maxResults;
    }

    @Override
    public String toString() {
        return String.format("Cursor [%s %s]", maxResults, offset);
    }
}
