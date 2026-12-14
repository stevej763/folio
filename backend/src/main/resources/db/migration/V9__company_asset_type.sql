-- What kind of listing a company is: a single share, an ETF, or a fund such as an investment trust.
-- NULL until classified (rows from before this column are filled in at startup); the UI treats it as STOCK.
ALTER TABLE company
    ADD COLUMN asset_type VARCHAR(8) CHECK (asset_type IN ('STOCK', 'ETF', 'FUND'));
