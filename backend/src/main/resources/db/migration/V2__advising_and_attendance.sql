CREATE TABLE advisors (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 code VARCHAR(30) NOT NULL UNIQUE,
 full_name VARCHAR(150) NOT NULL,
 email VARCHAR(150),
 phone VARCHAR(20),
 degree VARCHAR(100),
 department_id BIGINT NOT NULL,
 user_id BIGINT UNIQUE,
 FOREIGN KEY (department_id) REFERENCES departments(id),
 FOREIGN KEY (user_id) REFERENCES users(id)
);

ALTER TABLE classes ADD COLUMN advisor_id BIGINT;
ALTER TABLE classes ADD CONSTRAINT fk_class_advisor FOREIGN KEY (advisor_id) REFERENCES advisors(id);

CREATE TABLE study_plans (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 student_id BIGINT NOT NULL,
 semester_id BIGINT NOT NULL,
 status VARCHAR(12) NOT NULL,
 student_note VARCHAR(500) NOT NULL,
 advisor_note VARCHAR(500),
 submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 reviewed_at TIMESTAMP NULL,
 UNIQUE (student_id, semester_id),
 FOREIGN KEY (student_id) REFERENCES students(id),
 FOREIGN KEY (semester_id) REFERENCES semesters(id)
);

CREATE TABLE study_plan_sections (
 plan_id BIGINT NOT NULL,
 section_id BIGINT NOT NULL,
 PRIMARY KEY (plan_id, section_id),
 FOREIGN KEY (plan_id) REFERENCES study_plans(id),
 FOREIGN KEY (section_id) REFERENCES sections(id)
);

CREATE TABLE academic_warnings (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 student_id BIGINT NOT NULL,
 semester_id BIGINT NOT NULL,
 gpa DECIMAL(4,2) NOT NULL,
 threshold DECIMAL(4,2) NOT NULL,
 message VARCHAR(500) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (student_id) REFERENCES students(id),
 FOREIGN KEY (semester_id) REFERENCES semesters(id)
);

CREATE TABLE conduct_results (
 student_id BIGINT NOT NULL,
 semester_id BIGINT NOT NULL,
 score INT NOT NULL,
 comment_text VARCHAR(500) NOT NULL,
 confirmed BOOLEAN NOT NULL DEFAULT FALSE,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY (student_id, semester_id),
 FOREIGN KEY (student_id) REFERENCES students(id),
 FOREIGN KEY (semester_id) REFERENCES semesters(id)
);

CREATE TABLE attendance_sessions (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 section_id BIGINT NOT NULL,
 session_date DATE NOT NULL,
 slot INT NOT NULL,
 UNIQUE (section_id, session_date, slot),
 FOREIGN KEY (section_id) REFERENCES sections(id)
);

CREATE TABLE attendance_entries (
 session_id BIGINT NOT NULL,
 enrollment_id BIGINT NOT NULL,
 status VARCHAR(12) NOT NULL,
 PRIMARY KEY (session_id, enrollment_id),
 FOREIGN KEY (session_id) REFERENCES attendance_sessions(id),
 FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
);
