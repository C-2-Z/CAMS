-- CAMS | MySQL 8.4 LTS | 在新的项目库中执行一次
CREATE DATABASE IF NOT EXISTS cams CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE cams;
SET NAMES utf8mb4;

CREATE TABLE student (
    student_no VARCHAR(20) PRIMARY KEY,
    student_name VARCHAR(60) NOT NULL,
    admission_year SMALLINT UNSIGNED NOT NULL,
    CONSTRAINT ck_student_year CHECK (admission_year BETWEEN 1900 AND 2199),
    INDEX ix_student_year (admission_year, student_no)
) ENGINE=InnoDB;

CREATE TABLE teacher (
    teacher_no VARCHAR(20) PRIMARY KEY,
    teacher_name VARCHAR(60) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE course (
    course_no VARCHAR(20) PRIMARY KEY,
    course_name VARCHAR(100) NOT NULL,
    credits DECIMAL(4,1) NOT NULL,
    CONSTRAINT ck_course_credits CHECK (credits > 0 AND credits <= 30),
    INDEX ix_course_credits (credits, course_no)
) ENGINE=InnoDB;

CREATE TABLE teaching_class (
    class_id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    course_no VARCHAR(20) NOT NULL,
    teacher_no VARCHAR(20) NOT NULL,
    term_code CHAR(6) NOT NULL,
    section_no SMALLINT UNSIGNED NOT NULL,
    capacity SMALLINT UNSIGNED NOT NULL,
    CONSTRAINT uk_class_term_course_section UNIQUE (term_code, course_no, section_no),
    CONSTRAINT ck_class_term CHECK (term_code REGEXP '^[0-9]{4}-[12]$'),
    CONSTRAINT ck_class_section CHECK (section_no > 0),
    CONSTRAINT ck_class_capacity CHECK (capacity > 0),
    CONSTRAINT fk_class_course FOREIGN KEY (course_no) REFERENCES course (course_no),
    CONSTRAINT fk_class_teacher FOREIGN KEY (teacher_no) REFERENCES teacher (teacher_no),
    INDEX ix_class_course (course_no),
    INDEX ix_class_teacher_term (teacher_no, term_code)
) ENGINE=InnoDB;

CREATE TABLE enrollment (
    student_no VARCHAR(20) NOT NULL,
    class_id INT UNSIGNED NOT NULL,
    enrolled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    score DECIMAL(5,2) DEFAULT NULL,
    PRIMARY KEY (student_no, class_id),
    CONSTRAINT ck_enrollment_score CHECK (score IS NULL OR score BETWEEN 0 AND 100),
    CONSTRAINT fk_enrollment_student FOREIGN KEY (student_no) REFERENCES student (student_no),
    CONSTRAINT fk_enrollment_class FOREIGN KEY (class_id) REFERENCES teaching_class (class_id),
    INDEX ix_enrollment_class (class_id)
) ENGINE=InnoDB;
