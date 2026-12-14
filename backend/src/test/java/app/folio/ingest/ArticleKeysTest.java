package app.folio.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ArticleKeysTest {

    @Test
    void canonicalUrlDropsTrackingAndNoise() {
        assertThat(ArticleKeys.canonicalUrl("HTTPS://WWW.Example.co.uk/news/story/?utm_source=x&id=7&fbclid=y#top"))
                .isEqualTo("https://example.co.uk/news/story?id=7");
        assertThat(ArticleKeys.canonicalUrl("https://example.com/"))
                .isEqualTo("https://example.com");
    }

    @Test
    void onlyAbsoluteHttpsLinksAreAccepted() {
        assertThat(ArticleKeys.isHttpsUrl("https://www.bbc.co.uk/news/business-1")).isTrue();
        assertThat(ArticleKeys.isHttpsUrl(" HTTPS://Example.com/a?b=c ")).isTrue();

        assertThat(ArticleKeys.isHttpsUrl("http://example.com/story")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("javascript:alert(1)")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("JavaScript://example.com/%0aalert(1)")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("data:text/html,<script>alert(1)</script>")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("/relative/story")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("https:///no-host")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("https://bad host/")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl("")).isFalse();
        assertThat(ArticleKeys.isHttpsUrl(null)).isFalse();
    }

    @Test
    void normalizedTitleIgnoresPunctuationAndCase() {
        assertThat(ArticleKeys.normalizeTitle("Vodafone’s Q3: Beats — Again!"))
                .isEqualTo(ArticleKeys.normalizeTitle("vodafone s q3 beats again"));
    }
}
