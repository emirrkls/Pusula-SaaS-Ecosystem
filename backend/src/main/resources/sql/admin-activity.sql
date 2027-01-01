-- One snapshot, no customer contacts, account names, event payloads or IPs.
-- Operational created_at fields are UTC timestamps. Audit timestamps are timestamptz.
WITH tenants AS (
    SELECT c.id, c.created_at, p.max_customers, p.max_monthly_tickets
    FROM companies c LEFT JOIN plans p ON p.name = CASE
        WHEN c.patron_started_at <= now() AND c.patron_ends_at > now()
             AND c.patron_closed_at IS NULL AND c.patron_converted_at IS NULL
             AND coalesce(c.plan_type, 'CIRAK') = 'CIRAK' AND c.subscription_status = 'ACTIVE'
             AND NOT coalesce(c.is_read_only, false) AND c.subscription_expires_at IS NULL
             AND c.subscription_provider IS NULL AND c.external_subscription_id IS NULL
             AND c.iyzico_subscription_id IS NULL AND c.app_store_transaction_hash IS NULL AND c.trial_ends_at IS NULL
        THEN 'PATRON' ELSE coalesce(c.plan_type, 'CIRAK') END
    WHERE NOT c.is_deleted
), accounts AS (
    SELECT u.id, u.company_id, u.role, u.created_at
    FROM users u JOIN tenants t ON t.id = u.company_id
    WHERE NOT u.is_deleted AND u.role IN ('COMPANY_ADMIN','TECHNICIAN')
), events AS (
    SELECT a.company_id, a.user_id, a.timestamp AS at_time,
           CASE WHEN a.entity_type = 'AUTH' THEN 'login' ELSE 'action' END AS kind
    FROM audit_logs a JOIN accounts u ON u.id = a.user_id AND u.company_id = a.company_id
    WHERE NOT a.is_deleted AND (
        (a.entity_type = 'AUTH' AND a.action_type IN ('LOGIN_SUCCESS','LOGIN_SUCCESS_APPLE','LOGIN_SUCCESS_GOOGLE'))
        OR (a.entity_type <> 'AUTH' AND a.action_type NOT IN ('LOGIN_FAILED','AUTH_FAILED','LOGOUT'))
    )
    -- Unattributed records count for the business, never for an arbitrary admin/assignee.
    UNION ALL SELECT company_id, NULL, created_at AT TIME ZONE 'UTC', 'customer' FROM customers WHERE NOT is_deleted
    UNION ALL SELECT company_id, NULL, created_at AT TIME ZONE 'UTC', 'ticket' FROM service_tickets WHERE NOT is_deleted
    UNION ALL SELECT company_id, NULL, created_at AT TIME ZONE 'UTC', 'proposal' FROM proposals WHERE NOT is_deleted
    UNION ALL SELECT company_id, NULL, created_at AT TIME ZONE 'UTC', 'stock' FROM inventory WHERE NOT is_deleted
    UNION ALL SELECT company_id, NULL, created_at AT TIME ZONE 'UTC', 'device' FROM commercial_devices WHERE NOT is_deleted
), totals AS (
    SELECT company_id, CASE WHEN grouping(user_id) = 0 THEN user_id END AS account_id,
           max(at_time) FILTER (WHERE kind = 'login') AS last_login,
           max(at_time) FILTER (WHERE kind <> 'login') AS last_operation,
           count(DISTINCT CAST(at_time AT TIME ZONE 'Europe/Istanbul' AS date))
             FILTER (WHERE kind <> 'login' AND at_time >= ? AND at_time <= ?) AS active_days,
           count(*) FILTER (WHERE kind = 'customer') AS customers,
           count(*) FILTER (WHERE kind = 'ticket') AS tickets,
           count(*) FILTER (WHERE kind = 'ticket' AND at_time >= ? AND at_time < ?) AS monthly_tickets
    FROM events
    GROUP BY GROUPING SETS ((company_id), (company_id, user_id))
    HAVING grouping(user_id) = 1 OR user_id IS NOT NULL
), subjects AS (
    SELECT id AS company_id, CAST(NULL AS bigint) AS account_id, CAST(NULL AS varchar) AS role, created_at FROM tenants
    UNION ALL SELECT company_id, id, role, created_at FROM accounts
)
SELECT s.company_id, s.account_id, s.role, s.created_at AT TIME ZONE 'UTC' AS registered_at,
       a.last_login, a.last_operation, coalesce(a.active_days, 0) AS active_days,
       coalesce(a.customers, 0) AS customers, coalesce(a.tickets, 0) AS tickets,
       coalesce(a.monthly_tickets, 0) AS monthly_tickets, t.max_customers, t.max_monthly_tickets
FROM subjects s JOIN tenants t ON t.id = s.company_id
LEFT JOIN totals a ON a.company_id = s.company_id AND coalesce(a.account_id,-1) = coalesce(s.account_id,-1)
ORDER BY s.company_id, s.account_id NULLS FIRST;
