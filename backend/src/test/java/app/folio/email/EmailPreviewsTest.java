package app.folio.email;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import app.folio.email.EmailPreviews.Sample;

class EmailPreviewsTest {

    @Test
    void coversEveryKindWithUniqueNames() {
        List<Sample> samples = EmailPreviews.samples();
        assertThat(samples).extracting(Sample::kind).contains(EmailKind.values());
        assertThat(samples).extracting(Sample::name).doesNotHaveDuplicates();
    }

    @Test
    void rendersTheSameBytesEveryTime() {
        assertThat(EmailPreviews.samples()).isEqualTo(EmailPreviews.samples());
    }

    @Test
    void showsTheStatesTheyAreNamedFor() {
        assertThat(email("daily-stale").text()).contains("No newer snapshot was taken");
        assertThat(email("daily-first").text()).doesNotContain("Change since");
        assertThat(email("weekly-so-far").subject()).endsWith("(so far)");
        assertThat(email("weekly").subject()).doesNotContain("so far");
        assertThat(email("weekly").text()).contains("…and 2 more trades").contains("Dividends expected");
        assertThat(email("weekly-first").text()).contains("since tracking began on Wed 9 Dec");
        assertThat(email("yearly").text()).contains("Month by month").doesNotContain("What happened");
        assertThat(email("daily").text()).contains("What happened (AI generated)");
        assertThat(email("weekly").text()).contains("What happened (AI generated)");
        assertThat(email("daily-stale").text()).doesNotContain("What happened");
        assertThat(email("weekly-first").text()).contains(EmailFormat.NOTHING_HAPPENED).doesNotContain("AI generated");
        assertThat(EmailFormat.whatHappenedText(EmailFormat.SUMMARY_FAILED)).doesNotContain("AI generated");
        assertThat(EmailFormat.whatHappenedHtml(EmailFormat.SUMMARY_FAILED)).doesNotContain("AI generated");
        assertThat(email("weekly-first").html()).contains("nothing interesting").doesNotContain("AI generated");
    }

    @Test
    void writesEachEmailAndAnIndex(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("emails");
        Files.createDirectories(out);
        Files.writeString(out.resolve("removed-sample.html"), "old");

        EmailPreviews.main(new String[] {out.toString()});

        assertThat(out.resolve("removed-sample.html")).doesNotExist();
        assertThat(out.resolve("weekly.html")).content().startsWith("<!DOCTYPE html>");
        assertThat(out.resolve("weekly.txt")).content().startsWith("Subject: Weekly Portfolio Round-up");
        assertThat(out.resolve("index.html")).content().contains("href=\"yearly.html\"");
    }

    private static DailySummaryRenderer.Email email(String name) {
        return EmailPreviews.samples().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow()
                .email();
    }
}
