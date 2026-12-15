package app.folio.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import app.folio.config.AppProperties;
import app.folio.market.Symbols.ParsedSymbol;

class QuoteServiceTest {

    private static final ParsedSymbol VOD = Symbols.parse("VOD.L");

    private final CountDownLatch release = new CountDownLatch(1);
    private final AtomicInteger calls = new AtomicInteger();
    private final QuoteProvider provider = new QuoteProvider() {
        @Override
        public String name() {
            return "fake";
        }

        @Override
        public boolean supports(ParsedSymbol symbol) {
            return true;
        }

        @Override
        public Optional<Quote> quote(ParsedSymbol symbol) {
            calls.incrementAndGet();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return Optional.of(new Quote(symbol.symbol(), new BigDecimal("115.5"), "GBX", null, null, null,
                    Instant.now(), "fake"));
        }
    };
    private final QuoteService service = new QuoteService(List.of(provider), mock(YahooQuoteProvider.class),
            new AppProperties(null, null, null, null, null));

    @AfterEach
    void stop() {
        release.countDown();
        service.shutdown();
    }

    @Test
    void cachedQuoteAnswersAtOnceAndFillsInInTheBackground() {
        assertThat(service.isPending(VOD)).isTrue();

        // The provider is blocked, yet the call returns straight away.
        assertThat(service.cachedQuote(VOD)).isEmpty();
        assertThat(service.isPending(VOD)).isTrue();

        release.countDown();
        waitUntilPriced(VOD);
        assertThat(service.cachedQuote(VOD)).hasValueSatisfying(q -> assertThat(q.price()).isEqualByComparingTo("115.5"));
        assertThat(calls).hasValue(1);
    }

    @Test
    void queuesOneRefreshPerSymbolAtATime() {
        service.cachedQuote(VOD);
        service.cachedQuote(VOD);
        service.cachedQuote(VOD);

        release.countDown();
        waitUntilPriced(VOD);
        assertThat(calls).hasValue(1);
    }

    @Test
    void quoteStillWaitsForAPrice() {
        release.countDown();

        assertThat(service.quote(VOD)).isPresent();
        assertThat(service.isPending(VOD)).isFalse();
    }

    private void waitUntilPriced(ParsedSymbol symbol) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (service.isPending(symbol)) {
            assertThat(System.nanoTime()).as("price fetched in time").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }
}
