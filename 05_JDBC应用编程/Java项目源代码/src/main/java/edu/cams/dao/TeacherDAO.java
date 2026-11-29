package edu.cams.dao;

import edu.cams.util.Checks;
import edu.cams.util.ConnectionFactory;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class TeacherDAO extends BaseDAO {
    public TeacherDAO(ConnectionFactory connections) { super(connections); }

    public int add(String no, String name) throws SQLException {
        return update("INSERT INTO teacher (teacher_no, teacher_name) VALUES (?, ?)",
                Checks.text(no, 20, "工号"), Checks.text(name, 60, "姓名"));
    }

    public List<Map<String, Object>> list() throws SQLException {
        return query("SELECT teacher_no, teacher_name FROM teacher ORDER BY teacher_no");
    }

    public List<Map<String, Object>> find(String no) throws SQLException {
        return query("SELECT teacher_no, teacher_name FROM teacher WHERE teacher_no = ?", Checks.text(no, 20, "工号"));
    }

    public int edit(String no, String name) throws SQLException {
        return update("UPDATE teacher SET teacher_name = ? WHERE teacher_no = ?",
                Checks.text(name, 60, "姓名"), Checks.text(no, 20, "工号"));
    }

    public int delete(String no) throws SQLException {
        return update("DELETE FROM teacher WHERE teacher_no = ?", Checks.text(no, 20, "工号"));
    }
}
