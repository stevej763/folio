package app.newstracker.ingest;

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
    void normalizedTitleIgnoresPunctuationAndCase() {
        assertThat(ArticleKeys.normalizeTitle("Vodafone’s Q3: Beats — Again!"))
                .isEqualTo(ArticleKeys.normalizeTitle("vodafone s q3 beats again"));
    }
}
