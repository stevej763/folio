package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import app.folio.IntegrationTest;
import app.folio.email.DailySummary.Mover;

class DailySummaryServiceTest extends IntegrationTest {

    // 14 Dec 2026 is a Monday.
    static final LocalDate THU = LocalDate.of(2026, 12, 10);
    static final LocalDate FRI = LocalDate.of(2026, 12, 11);
    static final LocalDate SAT = LocalDate.of(2026, 12, 12);
    static final LocalDate SUN = LocalDate.of(2026, 12, 13);
    static final LocalDate MON = LocalDate.of(2026, 12, 14);
    static final LocalDate TUE = LocalDate.of(2026, 12, 15);
    static final LocalDate WED = LocalDate.of(2026, 12, 16);

    @Autowired
    DailySummaryService service;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from position_snapshot");
        jdbc.update("delete from portfolio_snapshot");
        jdbc.update("delete from broker_transaction");
        jdbc.update("delete from bank_holiday");
        jdbc.update("delete from index_snapshot");
        jdbc.update("delete from company where symbol like 'EMAILTEST%'");
    }

    @Test
    void nothingWithoutSnapshots() {
        assertThat(service.summary(TUE)).isEmpty();
    }

    @Test
    void comparesYesterdaysCloseWithTheDayBefore() {
        portfolio(FRI, "1000.00", "100.00");
        portfolio(MON, "1050.00", "100.00");

        DailySummary s = service.summary(TUE).orElseThrow();

        assertThat(s.asOf()).isEqualTo(MON);
        assertThat(s.baseline()).isEqualTo(FRI);
        assertThat(s.stale()).isFalse();
        assertThat(s.value()).isEqualByComparingTo("1050.00");
        assertThat(s.cash()).isEqualByComparingTo("100.00");
        assertThat(s.dayChange()).isEqualByComparingTo("50.00");
        assertThat(s.dayChangePercent()).isEqualByComparingTo("5.00");
        assertThat(s.totalGain()).isNull(); // no deposits synced yet
    }

    @Test
    void onMondayItReportsFridayAgainstThursdaySkippingTheWeekend() {
        portfolio(THU, "1000.00", "0");
        portfolio(FRI, "990.00", "0");
        portfolio(SAT, "990.00", "0");
        portfolio(SUN, "990.00", "0");

        DailySummary s = service.summary(MON).orElseThrow();

        assertThat(s.asOf()).isEqualTo(FRI);
        assertThat(s.baseline()).isEqualTo(THU);
        assertThat(s.stale()).isFalse();
        assertThat(s.dayChange()).isEqualByComparingTo("-10.00");
        assertThat(s.dayChangePercent()).isEqualByComparingTo("-1.00");
    }

    @Test
    void aDepositIsNotCountedAsAGain() {
        deposit(THU, "1000.00");
        deposit(FRI, "500.00");
        portfolio(THU, "1000.00", "1000.00");
        portfolio(FRI, "1520.00", "520.00");

        DailySummary s = service.summary(MON).orElseThrow();

        assertThat(s.dayChange()).isEqualByComparingTo("20.00");
        assertThat(s.dayChangePercent()).isEqualByComparingTo("2.00");
        assertThat(s.netContributed()).isEqualByComparingTo("1500.00");
        assertThat(s.totalGain()).isEqualByComparingTo("20.00");
    }

    @Test
    void saysSoWhenYesterdaysSnapshotIsMissing() {
        portfolio(FRI, "1000.00", "0");
        portfolio(MON, "1010.00", "0");

        DailySummary s = service.summary(WED).orElseThrow();

        assertThat(s.asOf()).isEqualTo(MON);
        assertThat(s.stale()).isTrue();
    }

    @Test
    void theFirstSnapshotHasNoChange() {
        portfolio(MON, "1000.00", "0");

        DailySummary s = service.summary(TUE).orElseThrow();

        assertThat(s.baseline()).isNull();
        assertThat(s.value()).isEqualByComparingTo("1000.00");
        assertThat(s.dayChange()).isNull();
        assertThat(s.gainers()).isEmpty();
        assertThat(s.losers()).isEmpty();
    }

    @Test
    void ranksTheBiggestMoversByPriceChange() {
        long a = company("EMAILTESTA", "Alpha plc");
        long b = company("EMAILTESTB", "Beta plc");
        long c = company("EMAILTESTC", "Gamma Inc");
        portfolio(FRI, "1000.00", "0");
        portfolio(MON, "1000.00", "0");
        // Pence-priced: up 10%, worth £220 now, so it added £20.
        position(FRI, "ISA", "A_EQ", a, "100", "GBX", "200.00");
        position(MON, "ISA", "A_EQ", a, "110", "GBX", "220.00");
        // Down 5% in pounds.
        position(FRI, "ISA", "B_EQ", b, "20", "GBP", "400.00");
        position(MON, "ISA", "B_EQ", b, "19", "GBP", "380.00");
        // A dollar wallet: up 2%, $102 now, converted at the (mocked) rate.
        when(fx.toGbp(any(), eq("USD"))).thenAnswer(i -> Optional.of(((BigDecimal) i.getArgument(0))
                .multiply(new BigDecimal("0.8"))));
        position(FRI, "INVEST", "C_US", c, "50", "USD", "100.00", "USD");
        position(MON, "INVEST", "C_US", c, "51", "USD", "102.00", "USD");
        // Bought on Monday: no price on Friday, so not a mover.
        position(MON, "ISA", "NEW_EQ", null, "10", "GBP", "10.00");

        DailySummary s = service.summary(TUE).orElseThrow();

        assertThat(s.gainers()).extracting(Mover::name).containsExactly("Alpha plc", "Gamma Inc");
        assertThat(s.gainers().get(0).changePercent()).isEqualByComparingTo("10.00");
        assertThat(s.gainers().get(0).impact()).isEqualByComparingTo("20.00");
        assertThat(s.gainers().get(0).symbol()).isEqualTo("EMAILTESTA");
        assertThat(s.gainers().get(1).impact()).isEqualByComparingTo("1.60");
        assertThat(s.losers()).singleElement().satisfies(m -> {
            assertThat(m.name()).isEqualTo("Beta plc");
            assertThat(m.changePercent()).isEqualByComparingTo("-5.00");
            assertThat(m.impact()).isEqualByComparingTo("-20.00");
        });
    }

    @Test
    void skipsBankHolidaysOnBothSidesOfTheComparison() {
        holiday(MON, "Made-up Monday");
        portfolio(THU, "1000.00", "0");
        portfolio(FRI, "1010.00", "0");
        portfolio(MON, "1010.00", "0"); // the snapshot still runs, but the market was shut
        portfolio(TUE, "1030.20", "0");

        DailySummary tuesday = service.summary(TUE).orElseThrow();
        assertThat(tuesday.asOf()).isEqualTo(FRI);
        assertThat(tuesday.stale()).isFalse(); // Monday was a holiday, so Friday is the last close

        DailySummary wednesday = service.summary(WED).orElseThrow();
        assertThat(wednesday.asOf()).isEqualTo(TUE);
        assertThat(wednesday.baseline()).isEqualTo(FRI);
        assertThat(wednesday.dayChangePercent()).isEqualByComparingTo("2.00");
        assertThat(wednesday.stale()).isFalse();
    }

    @Test
    void comparesTheIndicesOverTheSameTwoCloses() {
        portfolio(THU, "1000.00", "0");
        portfolio(FRI, "1010.00", "0");
        index(THU, "^FTSE", "FTSE 100", "10000", null, THU);
        index(FRI, "^FTSE", "FTSE 100", "10050", "0.40", FRI); // own change is ignored: the closes give 0.50%
        index(FRI, "^FTMC", "FTSE 250", "20000", "-1.234", FRI); // no Thursday row: falls back to its own change
        index(THU, "^GSPC", "S&P 500", "6000", null, THU);
        index(FRI, "^GSPC", "S&P 500", "6000", "0", THU); // didn't trade on Friday: left out

        DailySummary s = service.summary(MON).orElseThrow();

        assertThat(s.indices()).extracting(DailySummary.IndexMove::label).containsExactly("FTSE 100", "FTSE 250");
        assertThat(s.indices().get(0).changePercent()).isEqualByComparingTo("0.50");
        assertThat(s.indices().get(1).changePercent()).isEqualByComparingTo("-1.23");
    }

    private void index(LocalDate day, String symbol, String label, String close, String changePercent,
                       LocalDate marketDate) {
        jdbc.update("""
                insert into index_snapshot (as_of, symbol, label, close, change_percent, market_date, taken_at)
                values (?, ?, ?, ?, ?, ?, now())""", Date.valueOf(day), symbol, label, new BigDecimal(close),
                changePercent == null ? null : new BigDecimal(changePercent), Date.valueOf(marketDate));
    }

    private void holiday(LocalDate day, String title) {
        jdbc.update("insert into bank_holiday (day, title, synced_at) values (?, ?, now())", Date.valueOf(day), title);
    }

    private void portfolio(LocalDate day, String value, String cash) {
        BigDecimal v = new BigDecimal(value);
        BigDecimal c = new BigDecimal(cash);
        jdbc.update("""
                insert into portfolio_snapshot (as_of, account, currency, total_value, cash, invested_value,
                    invested_cost, taken_at)
                values (?, 'ISA', 'GBP', ?, ?, ?, ?, now())""", Date.valueOf(day), v, c, v.subtract(c), v.subtract(c));
    }

    private void deposit(LocalDate day, String amount) {
        jdbc.update("""
                insert into broker_transaction (account, reference, type, amount, currency, occurred_at)
                values ('ISA', ?, 'DEPOSIT', ?, 'GBP', ?)""", "ref-" + day,
                new BigDecimal(amount), java.sql.Timestamp.valueOf(day.atTime(12, 0)));
    }

    private long company(String symbol, String name) {
        return jdbc.queryForObject("""
                insert into company (symbol, base_symbol, market, country, currency, name)
                values (?, ?, 'UK', 'GB', 'GBX', ?) returning id""", Long.class, symbol, symbol, name);
    }

    private void position(LocalDate day, String account, String ticker, Long companyId, String price,
                          String priceCurrency, String walletValue) {
        position(day, account, ticker, companyId, price, priceCurrency, walletValue, "GBP");
    }

    private void position(LocalDate day, String account, String ticker, Long companyId, String price,
                          String priceCurrency, String walletValue, String walletCurrency) {
        jdbc.update("""
                insert into position_snapshot (as_of, account, broker_ticker, company_id, quantity, current_price,
                    price_currency, wallet_currency, wallet_value, wallet_cost)
                values (?, ?, ?, ?, 1, ?, ?, ?, ?, ?)""", Date.valueOf(day), account, ticker, companyId,
                new BigDecimal(price), priceCurrency, walletCurrency, new BigDecimal(walletValue),
                new BigDecimal(walletValue));
    }
}
