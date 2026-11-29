package edu.cams.dao;

import edu.cams.util.Checks;
import edu.cams.util.ConnectionFactory;
import edu.cams.util.Jdbc;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class TeachingClassDAO extends BaseDAO {
    public TeachingClassDAO(ConnectionFactory connections) { super(connections); }

    public record ClassData(String courseNo, String teacherNo, String term, int section, int capacity) {
        public ClassData {
            courseNo = Checks.text(courseNo, 20, "课程编号");
            teacherNo = Checks.text(teacherNo, 20, "工号");
            term = Checks.term(term);
            section = Checks.range(section, 1, 65535, "班序号");
            capacity = Checks.range(capacity, 1, 65535, "容量");
        }
    }

    public record LockedClass(String teacherNo, int capacity) { }

    public int add(ClassData data) throws SQLException {
        return update("INSERT INTO teaching_class (course_no, teacher_no, term_code, section_no, capacity) "
                + "VALUES (?, ?, ?, ?, ?)", data.courseNo(), data.teacherNo(), data.term(), data.section(), data.capacity());
    }

    public List<Map<String, Object>> list(String term, String teacherNo) throws SQLException {
        if (term != null) term = Checks.term(term);
        if (teacherNo != null) teacherNo = Checks.text(teacherNo, 20, "工号");
        return query("""
                SELECT tc.class_id, tc.term_code, tc.section_no, c.course_no, c.course_name,
                       t.teacher_no, t.teacher_name, tc.capacity, COUNT(e.student_no) AS enrolled_count,
                       CAST(tc.capacity AS SIGNED) - COUNT(e.student_no) AS seats_left
                FROM teaching_class tc
                JOIN course c ON c.course_no = tc.course_no
                JOIN teacher t ON t.teacher_no = tc.teacher_no
                LEFT JOIN enrollment e ON e.class_id = tc.class_id
                WHERE (? IS NULL OR tc.term_code = ?) AND (? IS NULL OR tc.teacher_no = ?)
                GROUP BY tc.class_id, tc.term_code, tc.section_no, c.course_no, c.course_name,
                         t.teacher_no, t.teacher_name, tc.capacity
                ORDER BY tc.term_code DESC, tc.class_id
                """, term, term, teacherNo, teacherNo);
    }

    /** All enrollment/withdrawal/grading/class-update transactions take this lock FIRST. */
    public LockedClass lock(Connection connection, long id) throws SQLException {
        var rows = Jdbc.query(connection,
                "SELECT teacher_no, capacity FROM teaching_class WHERE class_id = ? FOR UPDATE", Checks.classId(id));
        if (rows.isEmpty()) return null;
        return new LockedClass((String) rows.get(0).get("teacher_no"), ((Number) rows.get(0).get("capacity")).intValue());
    }

    public int edit(Connection connection, long id, ClassData data) throws SQLException {
        return Jdbc.update(connection, "UPDATE teaching_class SET course_no = ?, teacher_no = ?, term_code = ?, "
                        + "section_no = ?, capacity = ? WHERE class_id = ?",
                data.courseNo(), data.teacherNo(), data.term(), data.section(), data.capacity(), Checks.classId(id));
    }

    public int delete(Connection connection, long id) throws SQLException {
        return Jdbc.update(connection, "DELETE FROM teaching_class WHERE class_id = ?", Checks.classId(id));
    }
}
