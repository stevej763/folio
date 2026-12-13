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
                                   String notes, Instant addedAt, CompanyDto company) {

        static WatchlistItemDto from(WatchlistItem item) {
            return new WatchlistItemDto(item.getId(), item.getStatus(), item.getShares(), item.getCostBasis(),
                    item.getNotes(), item.getAddedAt(), CompanyDto.from(item.getCompany()));
        }
    }

    public record AddRequest(@NotBlank String ticker,
                             @NotNull WatchlistStatus status,
                             @PositiveOrZero BigDecimal shares,
                             @PositiveOrZero BigDecimal costBasis,
                             @Size(max = 2000) String notes) {
    }

    /** Replaces all editable fields; send the current values for anything that should not change. */
    public record UpdateRequest(@NotNull WatchlistStatus status,
                                @PositiveOrZero BigDecimal shares,
                                @PositiveOrZero BigDecimal costBasis,
                                @Size(max = 2000) String notes) {
    }
}
