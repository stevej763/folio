package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

import app.newstracker.company.Company;

/**
 * A news source fetched once per run for all tracked companies together (general feeds, or APIs
 * that take several companies per request); items are matched against every tracked company.
 */
public interface FeedNewsProvider {

    String name();

    boolean isEnabled();

    List<RawArticle> fetchAll(Instant since, List<Company> tracked);
}
