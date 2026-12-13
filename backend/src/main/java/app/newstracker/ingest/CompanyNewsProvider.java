package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

import app.newstracker.company.Company;

/** A news source queried company by company (Yahoo RSS, Google News, Finnhub). */
public interface CompanyNewsProvider {

    /** Short stable id, stored with each article and cursor (e.g. "yahoo-rss"). */
    String name();

    /** False when the provider is not configured (e.g. no API key). */
    boolean isEnabled();

    /** Whether this source covers the company (e.g. Finnhub's free tier is US-only). */
    boolean supports(Company company);

    /** News about the company published since roughly {@code since}; duplicates are fine. */
    List<RawArticle> fetch(Company company, Instant since);
}
