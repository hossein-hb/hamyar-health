-- COMMITTED synthetic fixtures for the concurrency check. Run ONLY against the disposable hamyar_test database.
INSERT INTO users (email, password_hash, full_name, role_id) VALUES
    ('c.patient1@example.test', 'x', 'Concurrency Patient 1', 1),
    ('c.patient2@example.test', 'x', 'Concurrency Patient 2', 1),
    ('c.doctor@example.test',   'x', 'Concurrency Doctor',    3);
INSERT INTO doctors (user_id, specialty_id, license_number)
    SELECT id, (SELECT id FROM specialties WHERE name = 'Cardiology'), 'LIC-CONC' FROM users WHERE email = 'c.doctor@example.test';
INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, location_address)
    SELECT id, '2031-01-01 09:00+00', '2031-01-01 09:30+00', 'IN_PERSON', 'Test Clinic' FROM doctors WHERE license_number = 'LIC-CONC';
