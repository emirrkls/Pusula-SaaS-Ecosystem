-- Historic sales remain visible to office staff only.
ALTER TABLE retail_sales ADD COLUMN seller_id BIGINT;
CREATE INDEX ix_retail_seller_customer ON retail_sales(company_id,seller_id,customer_id,id);
