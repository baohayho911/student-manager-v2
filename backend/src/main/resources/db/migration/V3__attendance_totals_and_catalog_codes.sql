ALTER TABLE attendance_sessions ADD COLUMN period_count INT;
ALTER TABLE sections ADD COLUMN planned_periods INT;
ALTER TABLE sections ADD COLUMN count_excused_absences BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE students ADD COLUMN admission_year INT;
ALTER TABLE classes ADD COLUMN admission_year INT;
ALTER TABLE classes ADD COLUMN education_type VARCHAR(4);

CREATE TABLE catalog_code_lock (id INT PRIMARY KEY);
INSERT INTO catalog_code_lock (id) VALUES (1);
CREATE TABLE catalog_code_sequences (
  prefix_key VARCHAR(40) PRIMARY KEY,
  last_number INT NOT NULL
);
