package app.newstracker.company;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.newstracker.finnhub.FinnhubModels.SymbolMatch;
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
    public List<SymbolMatch> search(@RequestParam("q") String query) {
        return companies.search(query);
    }

    @GetMapping("/{ticker}")
    public CompanyDto get(@PathVariable String ticker) {
        return CompanyDto.from(companies.get(ticker));
    }

    @PutMapping("/{ticker}/aliases")
    public CompanyDto updateAliases(@PathVariable String ticker, @Valid @RequestBody AliasesRequest request) {
        return CompanyDto.from(companies.updateAliases(ticker, request.aliases()));
    }

    public record AliasesRequest(@NotNull @Size(max = 20) List<@Size(min = 1, max = 100) String> aliases) {
    }
}
