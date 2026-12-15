package app.folio.summary;

/** The instructions for a filing summary. Raise {@code VERSION} when the wording changes. */
final class SummaryPrompt {

    static final int VERSION = 1;

    /** The model's reply when the text says too little to summarise. */
    static final String INSUFFICIENT = "INSUFFICIENT";

    static final String SYSTEM = "You summarise regulatory filings for a private investor who owns or watches the "
            + "company. Use only the text provided. Say what happened and what it means for a shareholder, with "
            + "the key figures. No investment advice. No preamble and do not restate the title or company name as "
            + "an opening. If the text is routine, say so plainly. If it does not contain enough to tell, reply "
            + "exactly INSUFFICIENT. Answer in two or three sentences, at most 70 words. Do not add up or calculate "
            + "totals or percentages yourself: quote only figures the text states, or list the parts. Write dates "
            + "like 8 December 2026 and use British English.";

    private SummaryPrompt() {
    }

    static String user(String company, String type, String title, String text) {
        return "Company: " + company + "\nFiling type: " + type + "\nTitle: " + title + "\n\n" + text;
    }
}
