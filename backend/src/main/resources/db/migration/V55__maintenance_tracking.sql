CREATE TABLE customer_equipment (
 id BIGSERIAL PRIMARY KEY, revision BIGINT NOT NULL DEFAULT 0,
 company_id BIGINT NOT NULL REFERENCES companies(id), customer_id BIGINT NOT NULL REFERENCES customers(id),
 label VARCHAR(160) NOT NULL, label_key VARCHAR(200) NOT NULL,
 due_date DATE, notify_on DATE, notified_on DATE,
 source_ticket_id BIGINT REFERENCES service_tickets(id), booked_ticket_id BIGINT UNIQUE REFERENCES service_tickets(id),
 UNIQUE(company_id,customer_id,label_key)
);
CREATE INDEX ix_equipment_due ON customer_equipment(notify_on,id) WHERE notified_on IS NULL AND booked_ticket_id IS NULL;
CREATE INDEX ix_equipment_office ON customer_equipment(company_id,due_date);
ALTER TABLE service_tickets ADD COLUMN job_type VARCHAR(32) CHECK(job_type IN ('INSTALLATION','MAINTENANCE','REPAIR','SURVEY','OTHER')),
 ADD COLUMN equipment_id BIGINT REFERENCES customer_equipment(id), ADD COLUMN next_maintenance_date DATE,
 ADD COLUMN maintenance_lead_days INTEGER CHECK(maintenance_lead_days BETWEEN 0 AND 365),
 ADD COLUMN maintenance_applied BOOLEAN NOT NULL DEFAULT FALSE;
