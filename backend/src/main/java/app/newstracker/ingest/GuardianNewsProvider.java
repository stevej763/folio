package app.newstracker.ingest;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.config.AppProperties;
import app.newstracker.guardian.GuardianClient;
import app.newstracker.guardian.GuardianClient.Result;
import app.newstracker.rss.RssParser;

/**
 * The Guardian, searched by company name, several companies per query ("Vodafone Group" OR "Lloyds
 * Banking Group" ...). Results are untagged: the relevance scorer keeps only items that name a company.
 */
@Component
public class GuardianNewsProvider implements FeedNewsProvider {

    private final GuardianClient guardian;
    private final int namesPerQuery;

    public GuardianNewsProvider(GuardianClient guardian, AppProperties props) {
        this.guardian = guardian;
        this.namesPerQuery = Math.max(1, props.providers().guardian().namesPerQuery());
    }

    @Override
    public String name() {
        return "guardian";
    }

    @Override
    public boolean isEnabled() {
        return guardian.isConfigured();
    }

    @Override
    public List<RawArticle> fetchAll(Instant since, List<Company> tracked) {
        List<String> names = tracked.stream().map(GoogleNewsProvider::searchName).distinct().toList();
        List<RawArticle> articles = new ArrayList<>();
        for (int i = 0; i < names.size(); i += namesPerQuery) {
            String query = names.subList(i, Math.min(names.size(), i + namesPerQuery)).stream()
                    .map(n -> "\"" + n.replace("\"", "") + "\"")
                    .collect(Collectors.joining(" OR "));
            guardian.search(query, since.atZone(ZoneOffset.UTC).toLocalDate()).stream()
                    .filter(r -> r.webPublicationDate() != null && !r.webPublicationDate().isBefore(since))
                    .map(this::toRaw)
                    .forEach(articles::add);
        }
        return articles;
    }

    private RawArticle toRaw(Result r) {
        return new RawArticle(name(), r.id(), r.webUrl(), r.webTitle(), RssParser.plainText(r.trailText()),
                "The Guardian", null, r.webPublicationDate(), List.of(), null);
    }
}
