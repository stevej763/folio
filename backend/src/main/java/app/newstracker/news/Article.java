package app.newstracker.news;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "article")
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String provider;

    @Column(columnDefinition = "text")
    private String providerId;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false, unique = true)
    private String urlHash;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String titleNormHash;

    private String summary;
    @Column(columnDefinition = "text")
    private String publisher;
    private String imageUrl;

    @Column(nullable = false)
    private Instant publishedAt;

    @Column(nullable = false)
    private Instant fetchedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private String raw;

    protected Article() {
    }

    public Article(String provider, String providerId, String url, String urlHash, String title,
                   String titleNormHash, String summary, String publisher, String imageUrl,
                   Instant publishedAt, Instant fetchedAt, String raw) {
        this.provider = provider;
        this.providerId = providerId;
        this.url = url;
        this.urlHash = urlHash;
        this.title = title;
        this.titleNormHash = titleNormHash;
        this.summary = summary;
        this.publisher = publisher;
        this.imageUrl = imageUrl;
        this.publishedAt = publishedAt;
        this.fetchedAt = fetchedAt;
        this.raw = raw;
    }

    public Long getId() {
        return id;
    }

    public String getProvider() {
        return provider;
    }

    public String getUrl() {
        return url;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getPublisher() {
        return publisher;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getRaw() {
        return raw;
    }
}
