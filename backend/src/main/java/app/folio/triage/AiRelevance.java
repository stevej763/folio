package app.folio.triage;

/** The model's judgement of an article against one company. */
public enum AiRelevance {
    /** The company is the subject. */
    MAIN,
    /** About something else that materially affects the company. */
    AFFECTS,
    /** Named only in passing. */
    MENTION,
    /** Not about the company at all. */
    UNRELATED
}
