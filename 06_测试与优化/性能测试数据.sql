-- 由 benchmark_q8.py 在新建的空测试库中执行。
-- 基于任务 4 样本追加 6000 名虚构学生、120 个班和 120000 条选课。
CREATE TEMPORARY TABLE task6_numbers (n INT PRIMARY KEY);

INSERT INTO task6_numbers (n)
WITH digits(n) AS (
    SELECT 0 UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL
    SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL
    SELECT 8 UNION ALL SELECT 9
)
SELECT 1 + a.n + 10 * b.n + 100 * c.n + 1000 * d.n
FROM digits a CROSS JOIN digits b CROSS JOIN digits c CROSS JOIN digits d
WHERE a.n + 10 * b.n + 100 * c.n + 1000 * d.n < 6000;

START TRANSACTION;

INSERT INTO student (student_no, student_name, admission_year)
SELECT CONCAT('B', LPAD(n, 4, '0')), CONCAT('合成学生', n), 2025
FROM task6_numbers;

INSERT INTO teaching_class (class_id, course_no, teacher_no, term_code, section_no, capacity)
SELECT 10000 + n, 'C001', 'T001', IF(n <= 60, '2026-1', '2025-2'), 100 + n, 1000
FROM task6_numbers WHERE n <= 120;

INSERT INTO enrollment (student_no, class_id, enrolled_at, score)
WITH class_offsets(n) AS (
    SELECT 0 UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL
    SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL
    SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL
    SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15 UNION ALL
    SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19
)
SELECT CONCAT('B', LPAD(s.n, 4, '0')),
       10001 + MOD(s.n - 1 + o.n, 120),
       '2025-09-01 09:00:00',
       IF(MOD(s.n + o.n, 7) = 0, NULL, MOD(s.n + 13 * o.n, 101))
FROM task6_numbers s CROSS JOIN class_offsets o;

COMMIT;
DROP TEMPORARY TABLE task6_numbers;
