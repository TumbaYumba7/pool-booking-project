INSERT INTO service(service_id, name, category, duration_minutes, base_price)
VALUES (1, 'Групповое занятие по плаванию', 'group', 60, 1200.00);
INSERT INTO employee(employee_id, full_name, role)
VALUES (1, 'Петрова Анна Сергеевна', 'instructor');
INSERT INTO pool_resource(resource_id, name, resource_type, capacity)
VALUES (1, 'Большой бассейн', 'pool', 8);
INSERT INTO client(client_id, full_name, phone, email)
VALUES (1, 'Иванов Иван Иванович', '+7 900 000-00-00', 'ivan@example.ru'),
       (2, 'Второй посетитель', NULL, NULL),
       (3, 'Третий посетитель', NULL, NULL);
INSERT INTO training_session(session_id, service_id, employee_id, resource_id, starts_at, ends_at, capacity, status)
VALUES (10, 1, 1, 1, NOW() + INTERVAL '1 day', NOW() + INTERVAL '1 day 1 hour', 2, 'open');

-- Explicit sample IDs do not advance identity sequences.
SELECT setval(pg_get_serial_sequence('service', 'service_id'), MAX(service_id)) FROM service;
SELECT setval(pg_get_serial_sequence('employee', 'employee_id'), MAX(employee_id)) FROM employee;
SELECT setval(pg_get_serial_sequence('pool_resource', 'resource_id'), MAX(resource_id)) FROM pool_resource;
SELECT setval(pg_get_serial_sequence('client', 'client_id'), MAX(client_id)) FROM client;
SELECT setval(pg_get_serial_sequence('training_session', 'session_id'), MAX(session_id)) FROM training_session;
