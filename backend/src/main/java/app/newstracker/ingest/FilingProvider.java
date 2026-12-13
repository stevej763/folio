package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;

import app.newstracker.company.Company;
import app.newstracker.filing.Filing;

/** A source of regulatory announcements or registry filings, queried company by company. */
public interface FilingProvider {

    /** Short stable id used for cursors and the admin API (e.g. "sec", "fca-rns"). */
    String name();

    boolean isEnabled();

    /** Whether this source has anything for the company (e.g. SEC needs a CIK, RNS needs an LEI). */
    boolean supports(Company company);

    /** Filings published since roughly {@code since}; duplicates are dropped by the store. */
    List<Filing> fetch(Company company, Instant since);
}
