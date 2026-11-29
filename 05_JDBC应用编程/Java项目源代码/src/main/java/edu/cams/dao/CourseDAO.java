package edu.cams.dao;

import edu.cams.util.Checks;
import edu.cams.util.ConnectionFactory;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class CourseDAO extends BaseDAO {
    public CourseDAO(ConnectionFactory connections) { super(connections); }

    public int add(String no, String name, BigDecimal credits) throws SQLException {
        return update("INSERT INTO course (course_no, course_name, credits) VALUES (?, ?, ?)",
                Checks.text(no, 20, "课程编号"), Checks.text(name, 100, "课程名"), Checks.credits(credits));
    }

    public List<Map<String, Object>> list() throws SQLException {
        return query("SELECT course_no, course_name, credits FROM course ORDER BY course_no");
    }

    public List<Map<String, Object>> find(String no) throws SQLException {
        return query("SELECT course_no, course_name, credits FROM course WHERE course_no = ?",
                Checks.text(no, 20, "课程编号"));
    }

    public int edit(String no, String name, BigDecimal credits) throws SQLException {
        return update("UPDATE course SET course_name = ?, credits = ? WHERE course_no = ?",
                Checks.text(name, 100, "课程名"), Checks.credits(credits), Checks.text(no, 20, "课程编号"));
    }

    public int delete(String no) throws SQLException {
        return update("DELETE FROM course WHERE course_no = ?", Checks.text(no, 20, "课程编号"));
    }
}
