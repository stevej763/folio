package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

/** A general news source fetched once per run; items are matched against every tracked company. */
public interface FeedNewsProvider {

    String name();

    boolean isEnabled();

    List<RawArticle> fetchAll(Instant since);
}
