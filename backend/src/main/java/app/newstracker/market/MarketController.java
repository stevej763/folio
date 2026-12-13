package app.newstracker.market;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class MarketController {

    private static final int MAX_SYMBOLS = 50;

    private final QuoteService quotes;

    public MarketController(QuoteService quotes) {
        this.quotes = quotes;
    }

    /** Latest quotes, e.g. /api/quotes?symbols=VOD.L,AAPL. London prices are in pence (GBX). */
    @GetMapping("/quotes")
    public Map<String, Quote> quotes(@RequestParam String symbols) {
        List<String> requested = Arrays.stream(symbols.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .distinct().toList();
        if (requested.size() > MAX_SYMBOLS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most " + MAX_SYMBOLS + " symbols");
        }
        return quotes.quotes(requested.stream().map(Symbols::parse).toList());
    }

    @GetMapping("/market/indices")
    public List<QuoteService.IndexQuote> indices() {
        return quotes.indices();
    }
}
