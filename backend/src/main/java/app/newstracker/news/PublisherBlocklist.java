package app.newstracker.news;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Publishers to ignore. Matching is on the publisher name, ignoring case and surrounding spaces.
 * Blocked articles are skipped at ingestion; ones already stored are hidden by the feed query.
 */
@Service
public class PublisherBlocklist {

    private final BlockedPublisherRepository repository;
    private volatile Set<String> keys;

    public PublisherBlocklist(BlockedPublisherRepository repository) {
        this.repository = repository;
    }

    public static String key(String publisher) {
        return publisher.trim().toLowerCase(Locale.ROOT);
    }

    public boolean isBlocked(String publisher) {
        if (publisher == null || publisher.isBlank()) {
            return false;
        }
        Set<String> current = keys;
        if (current == null) {
            current = reload();
        }
        return current.contains(key(publisher));
    }

    @Transactional(readOnly = true)
    public List<BlockedPublisher> list() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(BlockedPublisher::getNameKey))
                .toList();
    }

    @Transactional
    public BlockedPublisher add(String name) {
        if (name == null || name.isBlank() || name.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give the publisher's name as it appears in the feed.");
        }
        if (repository.existsByNameKey(key(name))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, name.trim() + " is already blocked.");
        }
        BlockedPublisher saved = repository.save(new BlockedPublisher(name));
        keys = null;
        return saved;
    }

    @Transactional
    public void remove(Long id) {
        if (!repository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        repository.deleteById(id);
        keys = null;
    }

    /** Re-reads the list from the database (e.g. after editing the table directly). */
    public synchronized Set<String> reload() {
        Set<String> fresh = repository.findAll().stream().map(BlockedPublisher::getNameKey).collect(Collectors.toUnmodifiableSet());
        keys = fresh;
        return fresh;
    }
}
