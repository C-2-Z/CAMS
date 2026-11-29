package edu.cams.dao;

import edu.cams.util.Checks;
import edu.cams.util.ConnectionFactory;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class StudentDAO extends BaseDAO {
    public StudentDAO(ConnectionFactory connections) { super(connections); }

    public int add(String no, String name, int year) throws SQLException {
        return update("INSERT INTO student (student_no, student_name, admission_year) VALUES (?, ?, ?)",
                Checks.text(no, 20, "学号"), Checks.text(name, 60, "姓名"), Checks.range(year, 1900, 2199, "入学年"));
    }

    public List<Map<String, Object>> list(Integer year) throws SQLException {
        if (year != null) Checks.range(year, 1900, 2199, "入学年");
        return query("SELECT student_no, student_name, admission_year FROM student "
                + "WHERE (? IS NULL OR admission_year = ?) ORDER BY student_no", year, year);
    }

    public List<Map<String, Object>> find(String no) throws SQLException {
        return query("SELECT student_no, student_name, admission_year FROM student WHERE student_no = ?",
                Checks.text(no, 20, "学号"));
    }

    public int edit(String no, String name, int year) throws SQLException {
        return update("UPDATE student SET student_name = ?, admission_year = ? WHERE student_no = ?",
                Checks.text(name, 60, "姓名"), Checks.range(year, 1900, 2199, "入学年"), Checks.text(no, 20, "学号"));
    }

    public int delete(String no) throws SQLException {
        return update("DELETE FROM student WHERE student_no = ?", Checks.text(no, 20, "学号"));
    }
}
