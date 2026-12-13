package app.newstracker.news;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleCompanyRepository extends JpaRepository<ArticleCompany, ArticleCompany.Key> {

    List<ArticleCompany> findByIdArticleId(Long articleId);
}
