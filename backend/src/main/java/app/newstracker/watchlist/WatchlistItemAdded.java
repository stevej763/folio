package app.newstracker.watchlist;

/** Published after a company is added to the watchlist, so its recent news can be backfilled. */
public record WatchlistItemAdded(Long companyId) {
}
