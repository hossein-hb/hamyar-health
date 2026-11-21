-- Add optional birth date to users.
ALTER TABLE users
    ADD COLUMN birth_date DATE;
