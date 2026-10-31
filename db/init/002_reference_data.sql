-- Reference data only. No users, no patient data, no credentials.
INSERT INTO roles (id, name) VALUES
    (1, 'PATIENT'),
    (2, 'ELDERLY'),
    (3, 'DOCTOR'),
    (4, 'ADMIN');

INSERT INTO session_types (code, display_name) VALUES
    ('IN_PERSON', 'In-person'),
    ('VIRTUAL',   'Virtual');

-- Example specialty list; the team/medical advisor may adjust it.
INSERT INTO specialties (name) VALUES
    ('General Practice'),
    ('Internal Medicine'),
    ('Cardiology'),
    ('Neurology'),
    ('Dermatology'),
    ('Orthopedics'),
    ('Ear, Nose and Throat'),
    ('Gastroenterology'),
    ('Psychiatry'),
    ('Pediatrics');
