CREATE TABLE retail_sales (
 id BIGSERIAL PRIMARY KEY, company_id BIGINT NOT NULL REFERENCES companies(id),
 customer_id BIGINT NOT NULL REFERENCES customers(id), request_key UUID NOT NULL,
 fingerprint VARCHAR(64) NOT NULL, sale_date DATE NOT NULL, payment VARCHAR(32) NOT NULL,
 total NUMERIC(19,2) NOT NULL CHECK(total>=0), installation_ticket_id BIGINT UNIQUE REFERENCES service_tickets(id),
 UNIQUE(company_id,request_key)
);
CREATE INDEX ix_retail_sales_customer ON retail_sales(company_id,customer_id,id);
CREATE TABLE retail_sale_lines (
 sale_id BIGINT NOT NULL REFERENCES retail_sales(id), position INTEGER NOT NULL,
 kind VARCHAR(16) NOT NULL CHECK(kind IN ('DEVICE','PART')), product_id BIGINT NOT NULL,
 label TEXT NOT NULL, quantity NUMERIC(19,3) NOT NULL CHECK(quantity>0),unit_price NUMERIC(19,2) NOT NULL CHECK(unit_price>=0),
 serial VARCHAR(128), months INTEGER NOT NULL CHECK(months BETWEEN 0 AND 600),provider VARCHAR(32),warranty_end DATE,
 PRIMARY KEY(sale_id,position)
);
