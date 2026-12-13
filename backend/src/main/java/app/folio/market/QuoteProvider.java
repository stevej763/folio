package app.folio.market;

import java.util.Optional;

import app.folio.market.Symbols.ParsedSymbol;

/** A source of latest prices. {@link QuoteService} tries providers in {@code @Order}. */
public interface QuoteProvider {

    String name();

    boolean supports(ParsedSymbol symbol);

    Optional<Quote> quote(ParsedSymbol symbol);
}
