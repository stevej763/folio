package app.folio.history;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/portfolio")
public class PortfolioHistoryController {

    private final PortfolioHistoryService history;
    private final PortfolioSnapshotService snapshots;
    private final IndexSnapshotService indices;

    public PortfolioHistoryController(PortfolioHistoryService history, PortfolioSnapshotService snapshots,
                                      IndexSnapshotService indices) {
        this.history = history;
        this.snapshots = snapshots;
        this.indices = indices;
    }

    /** Daily values in GBP, oldest first. Both dates are optional and inclusive. */
    @GetMapping("/history")
    public List<PortfolioHistoryService.Point> history(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return history.history(from, to);
    }

    @GetMapping("/contributions")
    public PortfolioHistoryService.Contributions contributions() {
        return history.contributions(snapshots.today());
    }

    @GetMapping("/history/status")
    public PortfolioSnapshotService.Status status() {
        return snapshots.status();
    }

    /** Takes today's snapshot now (it is replaced by the nightly one). Syncs first, so it can take a few seconds. */
    @PostMapping("/history/snapshot")
    public PortfolioSnapshotService.Outcome snapshotNow() {
        if (!snapshots.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Trading 212 is not set up");
        }
        PortfolioSnapshotService.Outcome outcome = snapshots.snapshot(snapshots.today());
        indices.snapshot(outcome.asOf());
        return outcome;
    }
}
