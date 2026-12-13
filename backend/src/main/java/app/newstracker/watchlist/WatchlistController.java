package app.newstracker.watchlist;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.newstracker.watchlist.WatchlistDtos.AddRequest;
import app.newstracker.watchlist.WatchlistDtos.UpdateRequest;
import app.newstracker.watchlist.WatchlistDtos.WatchlistItemDto;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/watchlist")
public class WatchlistController {

    private final WatchlistService watchlist;

    public WatchlistController(WatchlistService watchlist) {
        this.watchlist = watchlist;
    }

    @GetMapping
    public List<WatchlistItemDto> list() {
        return watchlist.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WatchlistItemDto add(@Valid @RequestBody AddRequest request) {
        return watchlist.add(request);
    }

    @PutMapping("/{id}")
    public WatchlistItemDto update(@PathVariable Long id, @Valid @RequestBody UpdateRequest request) {
        return watchlist.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id) {
        watchlist.remove(id);
    }
}
