package app.newstracker.watchlist;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import app.newstracker.company.Company;
import app.newstracker.company.CompanyService;
import app.newstracker.market.Currencies;
import app.newstracker.watchlist.WatchlistDtos.AddRequest;
import app.newstracker.watchlist.WatchlistDtos.UpdateRequest;
import app.newstracker.watchlist.WatchlistDtos.WatchlistItemDto;

@Service
public class WatchlistService {

    private final WatchlistRepository watchlist;
    private final CompanyService companies;
    private final ApplicationEventPublisher events;

    public WatchlistService(WatchlistRepository watchlist, CompanyService companies,
                            ApplicationEventPublisher events) {
        this.watchlist = watchlist;
        this.companies = companies;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<WatchlistItemDto> list() {
        return watchlist.findAllWithCompany().stream().map(WatchlistItemDto::from).toList();
    }

    /** Companies currently on the watchlist, for the news ingesters. */
    @Transactional(readOnly = true)
    public List<Company> trackedCompanies() {
        return watchlist.findAllWithCompany().stream().map(WatchlistItem::getCompany).toList();
    }

    @Transactional
    public WatchlistItemDto add(AddRequest request) {
        Company company = companies.getOrCreate(request.symbol());
        if (watchlist.existsByCompanyId(company.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, company.getSymbol() + " is already on the watchlist");
        }
        WatchlistItem item = new WatchlistItem(company);
        item.update(request.status(), request.shares(), request.costBasis(),
                costCurrency(request.costBasisCurrency(), company), request.notes());
        WatchlistItem saved = watchlist.save(item);
        events.publishEvent(new WatchlistItemAdded(company.getId()));
        return WatchlistItemDto.from(saved);
    }

    @Transactional
    public WatchlistItemDto update(Long id, UpdateRequest request) {
        WatchlistItem item = find(id);
        item.update(request.status(), request.shares(), request.costBasis(),
                costCurrency(request.costBasisCurrency(), item.getCompany()), request.notes());
        return WatchlistItemDto.from(item);
    }

    @Transactional
    public void remove(Long id) {
        watchlist.delete(find(id));
    }

    /** Validates the cost basis currency, defaulting to the listing's quote currency (GBX for London). */
    private static String costCurrency(String requested, Company company) {
        if (requested == null || requested.isBlank()) {
            return company.getCurrency();
        }
        String normalized = Currencies.normalize(requested);
        if (normalized == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown currency: " + requested);
        }
        return normalized;
    }

    private WatchlistItem find(Long id) {
        return watchlist.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No watchlist item " + id));
    }
}
