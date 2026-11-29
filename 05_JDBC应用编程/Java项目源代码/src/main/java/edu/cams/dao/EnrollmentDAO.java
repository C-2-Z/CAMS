package edu.cams.dao;

import edu.cams.util.Checks;
import edu.cams.util.ConnectionFactory;
import edu.cams.util.Jdbc;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class EnrollmentDAO extends BaseDAO {
    public EnrollmentDAO(ConnectionFactory connections) { super(connections); }

    public List<Map<String, Object>> find(Connection connection, String studentNo, long classId) throws SQLException {
        return Jdbc.query(connection, "SELECT score FROM enrollment WHERE student_no = ? AND class_id = ?",
                studentNo, classId);
    }

    public long count(Connection connection, long classId) throws SQLException {
        return ((Number) Jdbc.query(connection, "SELECT COUNT(*) AS n FROM enrollment WHERE class_id = ?",
                classId).get(0).get("n")).longValue();
    }

    public void add(Connection connection, String studentNo, long classId) throws SQLException {
        Jdbc.update(connection, "INSERT INTO enrollment (student_no, class_id) VALUES (?, ?)", studentNo, classId);
    }

    public void delete(Connection connection, String studentNo, long classId) throws SQLException {
        Jdbc.update(connection, "DELETE FROM enrollment WHERE student_no = ? AND class_id = ?", studentNo, classId);
    }

    public void grade(Connection connection, String studentNo, long classId, BigDecimal score) throws SQLException {
        Jdbc.update(connection, "UPDATE enrollment SET score = ? WHERE student_no = ? AND class_id = ?",
                score, studentNo, classId);
    }

    public List<Map<String, Object>> forStudent(String studentNo, String term) throws SQLException {
        if (term != null) term = Checks.term(term);
        return query("""
                SELECT s.student_no, s.student_name, tc.class_id, tc.term_code, tc.section_no,
                       c.course_no, c.course_name, c.credits, t.teacher_name, e.enrolled_at, e.score
                FROM student s
                JOIN enrollment e ON e.student_no = s.student_no
                JOIN teaching_class tc ON tc.class_id = e.class_id
                JOIN course c ON c.course_no = tc.course_no
                JOIN teacher t ON t.teacher_no = tc.teacher_no
                WHERE s.student_no = ? AND (? IS NULL OR tc.term_code = ?)
                ORDER BY tc.term_code DESC, tc.class_id
                """, Checks.text(studentNo, 20, "学号"), term, term);
    }

    public List<Map<String, Object>> roster(String teacherNo, long classId) throws SQLException {
        return query("""
                SELECT tc.class_id, c.course_name, tc.term_code, s.student_no, s.student_name, e.score
                FROM teaching_class tc
                JOIN course c ON c.course_no = tc.course_no
                LEFT JOIN enrollment e ON e.class_id = tc.class_id
                LEFT JOIN student s ON s.student_no = e.student_no
                WHERE tc.teacher_no = ? AND tc.class_id = ?
                ORDER BY s.student_no
                """, Checks.text(teacherNo, 20, "工号"), Checks.classId(classId));
    }

    public List<Map<String, Object>> statistics(String term) throws SQLException {
        if (term != null) term = Checks.term(term);
        return query("""
                SELECT tc.class_id, tc.term_code, tc.section_no, c.course_name, t.teacher_name, tc.capacity,
                       COUNT(e.student_no) AS enrolled_count,
                       CAST(tc.capacity AS SIGNED) - COUNT(e.student_no) AS seats_left,
                       COUNT(e.score) AS graded_count, ROUND(AVG(e.score), 2) AS average_score,
                       CASE WHEN COUNT(e.score) > 0 THEN
                         ROUND(100.0 * SUM(CASE WHEN e.score >= 60 THEN 1 ELSE 0 END) / COUNT(e.score), 2)
                       END AS pass_percent
                FROM teaching_class tc
                JOIN course c ON c.course_no = tc.course_no
                JOIN teacher t ON t.teacher_no = tc.teacher_no
                LEFT JOIN enrollment e ON e.class_id = tc.class_id
                WHERE (? IS NULL OR tc.term_code = ?)
                GROUP BY tc.class_id, tc.term_code, tc.section_no, c.course_name, t.teacher_name, tc.capacity
                ORDER BY tc.term_code DESC, tc.class_id
                """, term, term);
    }
}
