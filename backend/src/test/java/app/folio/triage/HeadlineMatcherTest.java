package app.folio.triage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HeadlineMatcherTest {

    @Test
    void matchesAllButIdenticalHeadlines() {
        assertThat(HeadlineMatcher.sameStory("Vodafone agrees sale of Italian business to Swisscom",
                "Vodafone agrees sale of its Italian business to Swisscom")).isTrue();
    }

    @Test
    void leavesDifferentWordingNumbersAndShortHeadlinesToTheModel() {
        assertThat(HeadlineMatcher.sameStory("Vodafone agrees sale of Italian business to Swisscom",
                "Swisscom to buy Vodafone Italy in eight billion euro deal")).isFalse();
        assertThat(HeadlineMatcher.sameStory("Apple reports record revenue for quarter 3 of the year",
                "Apple reports record revenue for quarter 4 of the year")).isFalse();
        assertThat(HeadlineMatcher.sameStory("Stocks to watch today", "Stocks to watch today")).isFalse();
    }
}
