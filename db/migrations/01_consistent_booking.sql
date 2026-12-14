-- Apply once to a database initialized with the previous version of this project.
-- Run without application writes. Incompatible records stop the migration.
BEGIN;

ALTER TABLE subscription
    ADD CONSTRAINT uq_subscription_id_client UNIQUE (subscription_id, client_id);
ALTER TABLE booking
    ADD CONSTRAINT fk_booking_subscription_client FOREIGN KEY (subscription_id, client_id)
        REFERENCES subscription(subscription_id, client_id),
    DROP CONSTRAINT booking_subscription_id_fkey;

DROP INDEX uq_booking_active_client_session;
CREATE UNIQUE INDEX uq_booking_active_client_session
    ON booking(client_id, session_id) WHERE status IN ('confirmed', 'attended');

-- Move sample identity sequences forward without reusing previously assigned IDs.
SELECT setval(pg_get_serial_sequence('service', 'service_id'),
    GREATEST(MAX(service_id), nextval(pg_get_serial_sequence('service', 'service_id')))) FROM service;
SELECT setval(pg_get_serial_sequence('employee', 'employee_id'),
    GREATEST(MAX(employee_id), nextval(pg_get_serial_sequence('employee', 'employee_id')))) FROM employee;
SELECT setval(pg_get_serial_sequence('pool_resource', 'resource_id'),
    GREATEST(MAX(resource_id), nextval(pg_get_serial_sequence('pool_resource', 'resource_id')))) FROM pool_resource;
SELECT setval(pg_get_serial_sequence('client', 'client_id'),
    GREATEST(MAX(client_id), nextval(pg_get_serial_sequence('client', 'client_id')))) FROM client;
SELECT setval(pg_get_serial_sequence('training_session', 'session_id'),
    GREATEST(MAX(session_id), nextval(pg_get_serial_sequence('training_session', 'session_id')))) FROM training_session;

COMMIT;
