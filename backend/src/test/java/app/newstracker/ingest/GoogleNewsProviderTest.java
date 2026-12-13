package app.newstracker.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GoogleNewsProviderTest {

    @Test
    void splitsPublisherOffHeadline() {
        var tp = GoogleNewsProvider.splitTitle("Former Vodafone chief to run EXA - Sky News", "Sky News");
        assertThat(tp.title()).isEqualTo("Former Vodafone chief to run EXA");
        assertThat(tp.publisher()).isEqualTo("Sky News");
    }

    @Test
    void keepsDashesThatAreNotThePublisher() {
        var tp = GoogleNewsProvider.splitTitle("FTSE 100 live - markets slip", "The Guardian");
        assertThat(tp.title()).isEqualTo("FTSE 100 live - markets slip");
        assertThat(tp.publisher()).isEqualTo("The Guardian");
    }
}
