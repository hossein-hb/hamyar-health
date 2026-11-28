-- The ELDERLY role is gone from the product: a patient account covers every self-service user.
-- Existing elderly accounts are not deleted; they become PATIENT rows so their appointments,
-- reminders and reviews keep pointing at a valid role.

UPDATE users
   SET role_id = (SELECT id FROM roles WHERE name = 'PATIENT')
 WHERE role_id = (SELECT id FROM roles WHERE name = 'ELDERLY');

DELETE FROM roles WHERE name = 'ELDERLY';

ALTER TABLE roles DROP CONSTRAINT ck_roles_name;
ALTER TABLE roles ADD CONSTRAINT ck_roles_name CHECK (name IN ('PATIENT', 'DOCTOR', 'ADMIN'));
