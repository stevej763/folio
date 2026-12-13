package app.newstracker.watchlist;

import java.math.BigDecimal;
import java.time.Instant;

import app.newstracker.company.CompanyDto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class WatchlistDtos {

    private WatchlistDtos() {
    }

    public record WatchlistItemDto(Long id, WatchlistStatus status, BigDecimal shares, BigDecimal costBasis,
                                   String costBasisCurrency, String notes, Instant addedAt,
                                   WatchlistSource source, Instant syncedAt, CompanyDto company) {

        public static WatchlistItemDto from(WatchlistItem item) {
            return new WatchlistItemDto(item.getId(), item.getStatus(), item.getShares(), item.getCostBasis(),
                    item.getCostBasisCurrency(), item.getNotes(), item.getAddedAt(), item.getSource(),
                    item.getSyncedAt(), CompanyDto.from(item.getCompany()));
        }
    }

    /**
     * {@code costBasis} is the average price paid per share. {@code costBasisCurrency} defaults to the
     * listing's quote currency (GBX, i.e. pence, for London); send "GBP" if you recorded it in pounds.
     */
    public record AddRequest(@NotBlank String symbol,
                             @NotNull WatchlistStatus status,
                             @PositiveOrZero BigDecimal shares,
                             @PositiveOrZero BigDecimal costBasis,
                             String costBasisCurrency,
                             @Size(max = 2000) String notes) {
    }

    /** Replaces all editable fields; send the current values for anything that should not change. */
    public record UpdateRequest(@NotNull WatchlistStatus status,
                                @PositiveOrZero BigDecimal shares,
                                @PositiveOrZero BigDecimal costBasis,
                                String costBasisCurrency,
                                @Size(max = 2000) String notes) {
    }
}
