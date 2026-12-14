package app.folio.history;

import static app.folio.TestCsrf.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import app.folio.IntegrationTest;
import app.folio.ingest.ProviderCursorRepository;
import app.folio.trading212.BrokerAccount;
import app.folio.trading212.BrokerAccountSnapshotRepository;
import app.folio.trading212.BrokerInstrumentRepository;
import app.folio.trading212.BrokerPositionRepository;
import app.folio.trading212.BrokerTransactionRepository;
import app.folio.trading212.HistorySyncService;
import app.folio.trading212.Trading212Models.AccountSummary;
import app.folio.trading212.Trading212Models.Cash;
import app.folio.trading212.Trading212Models.Instrument;
import app.folio.trading212.Trading212Models.Investments;
import app.folio.trading212.Trading212Models.Page;
import app.folio.trading212.Trading212Models.Position;
import app.folio.trading212.Trading212Models.Transaction;
import app.folio.trading212.Trading212Models.WalletImpact;
import app.folio.watchlist.WatchlistRepository;

@WithMockUser
class PortfolioHistoryTest extends IntegrationTest {

    @Autowired
    PortfolioSnapshotService snapshots;

    @Autowired
    HistorySyncService history;

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    BrokerPositionRepository positions;

    @Autowired
    BrokerInstrumentRepository instruments;

    @Autowired
    BrokerAccountSnapshotRepository accounts;

    @Autowired
    BrokerTransactionRepository transactions;

    @Autowired
    WatchlistRepository watchlist;

    @Autowired
    ProviderCursorRepository cursors;

    @BeforeEach
    void stub() {
        when(trading212.isConfigured()).thenReturn(true);
        when(trading212.accounts()).thenReturn(List.of(BrokerAccount.ISA));
        when(yahoo.chart(anyString())).thenReturn(Optional.empty());
        when(yahoo.search(anyString())).thenReturn(List.of());
        when(gleif.findByLegalName(anyString(), anyString())).thenReturn(List.of());
        when(trading212.orders(eq(BrokerAccount.ISA), any())).thenReturn(new Page<>(List.of(), null));
        when(trading212.dividends(eq(BrokerAccount.ISA), any())).thenReturn(new Page<>(List.of(), null));
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from position_snapshot");
        jdbc.update("delete from portfolio_snapshot");
        positions.deleteAll();
        instruments.deleteAll();
        accounts.deleteAll();
        transactions.deleteAll();
        watchlist.deleteAll();
        cursors.deleteAll();
    }

    @Test
    void snapshotSavesFreshFiguresAndReplacesTheSameDay() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 10);
        stubAccount("1000.00", "1200.00");

        var first = snapshots.snapshot(day);
        assertThat(first.saved()).containsExactly(BrokerAccount.ISA);
        assertThat(jdbc.queryForObject("select count(*) from position_snapshot where as_of = ?", Integer.class,
                java.sql.Date.valueOf(day))).isEqualTo(1);

        stubAccount("1100.00", "1300.00");
        snapshots.snapshot(day);

        mvc.perform(get("/api/portfolio/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].date").value("2026-12-10"))
                .andExpect(jsonPath("$[0].value").value(1300.00))
                .andExpect(jsonPath("$[0].investedValue").value(1100.00))
                .andExpect(jsonPath("$[0].cash").value(200.00));
        mvc.perform(get("/api/portfolio/history/status"))
                .andExpect(jsonPath("$.latest").value("2026-12-10"))
                .andExpect(jsonPath("$.days").value(1));
    }

    @Test
    void staleFiguresAfterAFailedSyncAreNotSaved() {
        stubAccount("1000.00", "1200.00");
        snapshots.snapshot(LocalDate.of(2026, 12, 10));
        // Make the stored figures old, then have the next sync fail.
        jdbc.update("update broker_account_snapshot set synced_at = now() - interval '1 day'");
        when(trading212.positions(BrokerAccount.ISA)).thenThrow(new IllegalStateException("down"));

        var outcome = snapshots.snapshot(LocalDate.of(2026, 12, 11));

        assertThat(outcome.saved()).isEmpty();
        assertThat(outcome.skipped()).singleElement().asString().contains("ISA");
        assertThat(snapshots.has(LocalDate.of(2026, 12, 11))).isFalse();
    }

    @Test
    void depositsAndWithdrawalsGiveNetContributed() throws Exception {
        when(trading212.transactions(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                tx("t3", "WITHDRAW", "-100", "2026-12-05T10:00:00Z"),
                tx("t2", "FEE", "-1.50", "2026-12-01T10:00:00Z"),
                tx("t1", "DEPOSIT", "1000", "2026-11-20T10:00:00Z")), "/api/v0/history/transactions?limit=50&cursor=9"));
        when(trading212.transactions(BrokerAccount.ISA, "/api/v0/history/transactions?limit=50&cursor=9"))
                .thenReturn(new Page<>(List.of(tx("t0", "DEPOSIT", "500", "2026-10-01T10:00:00Z")), null));

        stubAccount("1000.00", "1400.00");
        snapshots.snapshot(LocalDate.of(2026, 12, 1));   // syncs holdings, so the account currency is known

        var result = history.sync();
        assertThat(result.transactions()).isEqualTo(4);
        assertThat(history.status(BrokerAccount.ISA, HistorySyncService.Kind.TRANSACTIONS).count()).isEqualTo(4);

        snapshots.snapshot(LocalDate.of(2026, 12, 10));

        mvc.perform(get("/api/portfolio/history").param("from", "2026-12-01"))
                .andExpect(jsonPath("$[0].netContributed").value(1500))
                .andExpect(jsonPath("$[1].netContributed").value(1400));
        mvc.perform(get("/api/portfolio/contributions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netContributed").value(1400))
                .andExpect(jsonPath("$.firstDeposit").value("2026-10-01"))
                .andExpect(jsonPath("$.movements.length()").value(3));
    }

    @Test
    void cashMovementsWaitForTheAccountCurrency() {
        when(trading212.transactions(BrokerAccount.ISA, null)).thenReturn(new Page<>(List.of(
                tx("t1", "DEPOSIT", "1000", "2026-11-20T10:00:00Z")), null));

        var result = history.sync();

        assertThat(result.transactions()).isZero();
        assertThat(result.errors()).singleElement().asString().contains("currency");
        assertThat(history.status(BrokerAccount.ISA, HistorySyncService.Kind.TRANSACTIONS).lastSyncedAt()).isNull();
    }

    @Test
    void snapshotNowNeedsCsrfAndReturnsTheOutcome() throws Exception {
        stubAccount("1000.00", "1200.00");
        mvc.perform(post("/api/portfolio/history/snapshot")).andExpect(status().isForbidden());
        mvc.perform(post("/api/portfolio/history/snapshot").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved[0]").value("ISA"));
    }

    private void stubAccount(String invested, String total) {
        BigDecimal inv = new BigDecimal(invested);
        BigDecimal tot = new BigDecimal(total);
        when(trading212.positions(BrokerAccount.ISA)).thenReturn(List.of(new Position(
                new Instrument("ZZZl_EQ", "Nowhere plc", null, "GBX"), BigDecimal.TEN, BigDecimal.ZERO,
                BigDecimal.ONE, BigDecimal.ONE, Instant.parse("2025-01-01T00:00:00Z"),
                new WalletImpact("GBP", inv, inv, BigDecimal.ZERO, BigDecimal.ZERO))));
        when(trading212.accountSummary(BrokerAccount.ISA)).thenReturn(new AccountSummary(1L, "GBP", tot,
                new Cash(tot.subtract(inv), BigDecimal.ZERO, BigDecimal.ZERO),
                new Investments(inv, inv, BigDecimal.ZERO, BigDecimal.ZERO)));
    }

    private static Transaction tx(String ref, String type, String amount, String at) {
        return new Transaction(type, new BigDecimal(amount), null, ref, Instant.parse(at));
    }
}
