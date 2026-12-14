package app.folio.calendar;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.folio.history.PortfolioSnapshotService;

@RestController
@RequestMapping("/api/calendar/holidays")
public class BankHolidayController {

    private final TradingCalendar calendar;

    public BankHolidayController(TradingCalendar calendar) {
        this.calendar = calendar;
    }

    @GetMapping("/status")
    public TradingCalendar.Status status() {
        return calendar.status(today());
    }

    /** Syncs from GOV.UK now. A failure is reported in the result (and the status), not as an error. */
    @PostMapping("/sync")
    public TradingCalendar.Status sync() {
        calendar.sync();
        return calendar.status(today());
    }

    private static LocalDate today() {
        return LocalDate.now(PortfolioSnapshotService.LONDON);
    }
}
