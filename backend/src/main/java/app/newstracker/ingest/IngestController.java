package app.newstracker.ingest;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.newstracker.company.Company;
import app.newstracker.company.CompanyRepository;

@RestController
@RequestMapping("/api/admin/ingest")
public class IngestController {

    private final IngestService ingest;
    private final ProviderCursorRepository cursors;
    private final CompanyRepository companies;
    private final TaskExecutor executor;

    public IngestController(IngestService ingest, ProviderCursorRepository cursors, CompanyRepository companies,
                            @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.ingest = ingest;
        this.cursors = cursors;
        this.companies = companies;
        this.executor = executor;
    }

    public record CursorDto(String provider, String symbol, Instant lastFetchedAt, Instant lastSuccessAt,
                            String lastError) {
    }

    public record Status(List<IngestService.ProviderInfo> providers, List<CursorDto> cursors) {
    }

    @GetMapping("/status")
    public Status status() {
        Map<Long, String> symbols = companies.findAll().stream()
                .collect(Collectors.toMap(Company::getId, Company::getSymbol));
        List<CursorDto> cursorDtos = cursors.findAll().stream()
                .map(c -> new CursorDto(c.getProvider(), c.getCompanyId() == null ? null : symbols.get(c.getCompanyId()),
                        c.getLastFetchedAt(), c.getLastSuccessAt(), c.getLastError()))
                .toList();
        return new Status(ingest.providers(), cursorDtos);
    }

    /** Starts a run in the background (lifting any rate-limit pause); poll /status for the result. */
    @PostMapping("/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> run(@RequestParam String provider) {
        ingest.requireKnown(provider);
        ingest.resume(provider);
        executor.execute(() -> ingest.run(provider));
        return Map.of("provider", provider, "status", "started");
    }
}
