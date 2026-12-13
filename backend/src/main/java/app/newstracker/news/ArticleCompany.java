package app.newstracker.news;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Links an article to a company it is about, with how strongly it matched. */
@Entity
@Table(name = "article_company")
public class ArticleCompany {

    @EmbeddedId
    private Key id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MatchType matchType;

    @Column(nullable = false)
    private float relevance;

    private Float providerSentiment;

    protected ArticleCompany() {
    }

    public ArticleCompany(Long articleId, Long companyId, MatchType matchType, float relevance,
                          Float providerSentiment) {
        this.id = new Key(articleId, companyId);
        this.matchType = matchType;
        this.relevance = relevance;
        this.providerSentiment = providerSentiment;
    }

    /** Keeps the stronger of two matches for the same article and company. */
    public void mergeWith(MatchType otherType, float otherRelevance, Float otherSentiment) {
        if (otherRelevance > relevance) {
            relevance = otherRelevance;
            matchType = otherType;
        }
        if (providerSentiment == null) {
            providerSentiment = otherSentiment;
        }
    }

    public Key getId() {
        return id;
    }

    public MatchType getMatchType() {
        return matchType;
    }

    public float getRelevance() {
        return relevance;
    }

    public enum MatchType {
        PROVIDER_TAG,
        KEYWORD
    }

    @Embeddable
    public record Key(@Column(name = "article_id") Long articleId,
                      @Column(name = "company_id") Long companyId) implements Serializable {
    }
}
