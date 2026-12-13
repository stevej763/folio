-- Known data for the browser smoke tests. Runs before every test run (after the app has migrated
-- the schema), and resets the account to its first-start state: no permanent password yet.
TRUNCATE article_company, article, filing, provider_cursor, watchlist_item, company RESTART IDENTITY CASCADE;
UPDATE app_user SET password_hash = NULL, password_changed_at = NULL;
DELETE FROM blocked_publisher WHERE name_key NOT IN ('stockinvest.us', 'traders union');

INSERT INTO company (symbol, base_symbol, market, exchange_mic, exchange_name, country, currency, name, lei,
                     companies_house_number, cik, aliases)
VALUES ('VOD.L', 'VOD', 'UK', 'XLON', 'LSE', 'GB', 'GBX', 'Vodafone Group Public Limited Company',
        '213800TB53ELEUKM7Q61', '01833679', NULL, '{"Vodafone Group","Vodafone"}'),
       ('AAPL', 'AAPL', 'US', 'XNAS', 'NasdaqGS', 'US', 'USD', 'Apple Inc.', NULL, NULL, '0000320193', '{"Apple"}');

INSERT INTO watchlist_item (company_id, status, shares, cost_basis, cost_basis_currency)
VALUES (1, 'OWNED', 1000, 98.4, 'GBX'),
       (2, 'WATCHING', NULL, NULL, NULL);

INSERT INTO article (id, provider, url, url_hash, title, title_norm_hash, summary, publisher, published_at) VALUES
  (1, 'e2e', 'https://example.com/vod-towers', 'e2e-1', 'Vodafone completes tower sale', 'e2e-t1',
   'The telecoms group has finished selling its towers business.', 'Reuters', now() - interval '10 minutes'),
  (2, 'e2e', 'https://example.com/vod-upgrade', 'e2e-2', 'Vodafone shares climb after broker upgrade', 'e2e-t2',
   NULL, 'Wisevoter', now() - interval '30 minutes'),
  (3, 'e2e', 'https://example.com/aapl-chip', 'e2e-3', 'Apple unveils new chip', 'e2e-t3',
   NULL, 'Bloomberg', now() - interval '50 minutes');
SELECT setval('article_id_seq', 3);

INSERT INTO article_company (article_id, company_id, match_type, relevance) VALUES
  (1, 1, 'PROVIDER_TAG', 0.9),
  (2, 1, 'KEYWORD', 0.6),
  (3, 2, 'PROVIDER_TAG', 0.9);

INSERT INTO filing (company_id, source, external_id, type, category, title, url, filed_at, noisy) VALUES
  (1, 'FCA_NSM', 'e2e-rns-1', 'Trading Statement', 'Financial Results', 'Q3 Trading Update',
   'https://example.com/rns-1', now() - interval '20 minutes', false),
  (1, 'FCA_NSM', 'e2e-rns-2', 'Transaction in Own Shares', 'Corporate actions', 'Transaction in Own Shares',
   'https://example.com/rns-2', now() - interval '40 minutes', true);
