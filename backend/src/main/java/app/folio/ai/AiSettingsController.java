package app.folio.ai;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.folio.summary.ClaudeClient;

@RestController
@RequestMapping("/api/settings/ai")
public class AiSettingsController {

    private final AiSettings settings;
    private final ClaudeClient claude;

    public AiSettingsController(AiSettings settings, ClaudeClient claude) {
        this.settings = settings;
        this.claude = claude;
    }

    /** {@code available} is false until a Claude API key is set, and nothing runs without one. */
    public record AiSettingsDto(boolean filingSummaries, boolean newsTriage, boolean available) {
    }

    /** Either may be left out, to leave it as it is. */
    public record AiSettingsUpdate(Boolean filingSummaries, Boolean newsTriage) {
    }

    @GetMapping
    public AiSettingsDto get() {
        return dto(settings.get());
    }

    @PutMapping
    public AiSettingsDto update(@RequestBody AiSettingsUpdate update) {
        return dto(settings.update(update.filingSummaries(), update.newsTriage()));
    }

    private AiSettingsDto dto(AiSettings.Switches s) {
        return new AiSettingsDto(s.filingSummaries(), s.newsTriage(), claude.configured());
    }
}
