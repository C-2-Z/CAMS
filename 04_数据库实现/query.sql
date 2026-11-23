USE cams;
SET NAMES utf8mb4;

-- Q1 单表条件查询：2025 级学生
SELECT student_no, student_name, admission_year
FROM student WHERE admission_year = 2025 ORDER BY student_no;

-- Q2 单表条件查询：至少 3 学分的课程
SELECT course_no, course_name, credits
FROM course WHERE credits >= 3 ORDER BY credits DESC, course_no;

-- Q3 INNER JOIN：S001 各学期选课及成绩
SELECT s.student_no, s.student_name, tc.term_code, c.course_name, tc.section_no, e.score
FROM student s
JOIN enrollment e ON e.student_no = s.student_no
JOIN teaching_class tc ON tc.class_id = e.class_id
JOIN course c ON c.course_no = tc.course_no
WHERE s.student_no = 'S001'
ORDER BY tc.term_code, c.course_no, tc.section_no;

-- Q4 LEFT JOIN：班级名单，保留空班
SELECT tc.class_id, tc.term_code, s.student_no, s.student_name
FROM teaching_class tc
LEFT JOIN enrollment e ON e.class_id = tc.class_id
LEFT JOIN student s ON s.student_no = e.student_no
WHERE tc.term_code = '2026-1'
ORDER BY tc.class_id, s.student_no;

-- Q5 GROUP BY / HAVING：至少两人选课的教学班
SELECT class_id, COUNT(*) AS enrolled_count
FROM enrollment GROUP BY class_id HAVING COUNT(*) >= 2
ORDER BY enrolled_count DESC, class_id;

-- Q6 IN：本学期选过数据库系统的学生
SELECT student_no, student_name FROM student
WHERE student_no IN (
    SELECT e.student_no FROM enrollment e
    JOIN teaching_class tc ON tc.class_id = e.class_id
    WHERE tc.course_no = 'C001' AND tc.term_code = '2026-1'
)
ORDER BY student_no;

-- Q7 NOT EXISTS：本学期未选任何教学班的学生
SELECT s.student_no, s.student_name FROM student s
WHERE NOT EXISTS (
    SELECT 1 FROM enrollment e JOIN teaching_class tc ON tc.class_id = e.class_id
    WHERE e.student_no = s.student_no AND tc.term_code = '2026-1'
)
ORDER BY s.student_no;

-- Q8 复杂业务查询：开班容量、选课及成绩统计
SELECT tc.class_id, c.course_name, t.teacher_name, tc.capacity,
       COUNT(e.student_no) AS enrolled_count,
       CAST(tc.capacity AS SIGNED) - COUNT(e.student_no) AS seats_left,
       COUNT(e.score) AS graded_count,
       ROUND(AVG(e.score), 2) AS average_score,
       CASE WHEN COUNT(e.score) > 0 THEN
           ROUND(100.0 * SUM(CASE WHEN e.score >= 60 THEN 1 ELSE 0 END) / COUNT(e.score), 2)
       END AS pass_percent
FROM teaching_class tc
JOIN course c ON c.course_no = tc.course_no
JOIN teacher t ON t.teacher_no = tc.teacher_no
LEFT JOIN enrollment e ON e.class_id = tc.class_id
WHERE tc.term_code = '2026-1'
GROUP BY tc.class_id, c.course_name, t.teacher_name, tc.capacity
ORDER BY tc.class_id;
