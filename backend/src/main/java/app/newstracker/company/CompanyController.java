package app.newstracker.company;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.newstracker.company.CompanyService.SearchResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    private final CompanyService companies;

    public CompanyController(CompanyService companies) {
        this.companies = companies;
    }

    @GetMapping("/search")
    public List<SearchResult> search(@RequestParam("q") String query) {
        return companies.search(query);
    }

    @GetMapping("/{symbol}")
    public CompanyDto get(@PathVariable String symbol) {
        return CompanyDto.from(companies.get(symbol));
    }

    @PutMapping("/{symbol}/aliases")
    public CompanyDto updateAliases(@PathVariable String symbol, @Valid @RequestBody AliasesRequest request) {
        return CompanyDto.from(companies.updateAliases(symbol, request.aliases()));
    }

    /** Correct the LEI / Companies House number / CIK; send null to clear one. */
    @PutMapping("/{symbol}/identifiers")
    public CompanyDto updateIdentifiers(@PathVariable String symbol, @RequestBody IdentifiersRequest request) {
        return CompanyDto.from(companies.updateIdentifiers(symbol, request.lei(), request.companiesHouseNumber(),
                request.cik()));
    }

    public record AliasesRequest(@NotNull @Size(max = 20) List<@Size(min = 1, max = 100) String> aliases) {
    }

    public record IdentifiersRequest(String lei, String companiesHouseNumber, String cik) {
    }
}
