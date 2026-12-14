package app.folio.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import app.folio.IntegrationTest;
import app.folio.yahoo.YahooClient.ChartMeta;

class IndexSnapshotServiceTest extends IntegrationTest {

    static final LocalDate FRI = LocalDate.of(2026, 12, 11);

    @Autowired
    IndexSnapshotService service;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from index_snapshot");
    }

    @Test
    void savesEachIndexButNotExchangeRates() {
        long close = ZonedDateTime.of(FRI.atTime(16, 35), PortfolioSnapshotService.LONDON).toEpochSecond();
        when(yahoo.chart("^FTSE")).thenReturn(Optional.of(meta("^FTSE", "9850.5", "9800", close)));
        when(yahoo.chart("^FTMC")).thenReturn(Optional.empty());
        when(yahoo.chart("^GSPC")).thenThrow(new IllegalStateException("Yahoo said no"));

        assertThat(service.snapshot(FRI)).containsExactly("^FTSE");

        Map<String, Object> row = jdbc.queryForMap("select * from index_snapshot where as_of = ?", Date.valueOf(FRI));
        assertThat(row.get("symbol")).isEqualTo("^FTSE");
        assertThat(row.get("label")).isEqualTo("FTSE 100");
        assertThat((BigDecimal) row.get("close")).isEqualByComparingTo("9850.5");
        assertThat((BigDecimal) row.get("previous_close")).isEqualByComparingTo("9800");
        assertThat(row.get("market_date")).isEqualTo(Date.valueOf(FRI));
        assertThat(service.has(FRI)).isTrue();
        verify(yahoo, never()).chart("GBPUSD=X");
    }

    @Test
    void aSecondRunReplacesTheDay() {
        long close = ZonedDateTime.of(FRI.atTime(16, 35), PortfolioSnapshotService.LONDON).toEpochSecond();
        when(yahoo.chart(anyString())).thenReturn(Optional.empty());
        when(yahoo.chart("^FTSE")).thenReturn(Optional.of(meta("^FTSE", "9850.5", "9800", close)));
        service.snapshot(FRI);
        when(yahoo.chart("^FTSE")).thenReturn(Optional.of(meta("^FTSE", "9900", "9800", close)));
        service.snapshot(FRI);

        assertThat(jdbc.queryForObject("select close from index_snapshot where as_of = ?", BigDecimal.class,
                Date.valueOf(FRI))).isEqualByComparingTo("9900");
    }

    private static ChartMeta meta(String symbol, String price, String previous, long time) {
        return new ChartMeta(symbol, "GBP", "FGI", "FTSE Index", "INDEX", null, null, new BigDecimal(price),
                new BigDecimal(previous), null, time);
    }
}
