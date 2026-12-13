package app.newstracker.rss;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RssParserTest {

    @Test
    void parsesItemsAndGoogleSourceElement() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0"><channel><title>Feed</title>
                  <item>
                    <title>Vodafone shares rise - Sky News</title>
                    <link>https://news.google.com/rss/articles/abc?oc=5</link>
                    <guid isPermaLink="false">abc</guid>
                    <pubDate>Sat, 12 Dec 2026 07:44:59 GMT</pubDate>
                    <description>&lt;a href="x"&gt;Vodafone shares rise&lt;/a&gt;</description>
                    <source url="https://news.sky.com">Sky News</source>
                  </item>
                  <item><title>No date</title><link>https://x</link></item>
                </channel></rss>
                """;

        var items = RssParser.parse(xml.getBytes(StandardCharsets.UTF_8));

        assertThat(items).singleElement().satisfies(i -> {
            assertThat(i.title()).isEqualTo("Vodafone shares rise - Sky News");
            assertThat(i.source()).isEqualTo("Sky News");
            assertThat(i.guid()).isEqualTo("abc");
            assertThat(i.publishedAt()).isEqualTo(Instant.parse("2026-12-12T07:44:59Z"));
            assertThat(RssParser.plainText(i.description())).isEqualTo("Vodafone shares rise");
        });
    }

    @Test
    void rejectsDoctypesSoExternalEntitiesCannotBeRead() {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <rss><channel><item><title>&xxe;</title><link>https://x</link>
                <pubDate>Sat, 12 Dec 2026 07:44:59 GMT</pubDate></item></channel></rss>
                """;
        assertThatThrownBy(() -> RssParser.parse(xxe.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalStateException.class);
    }
}
