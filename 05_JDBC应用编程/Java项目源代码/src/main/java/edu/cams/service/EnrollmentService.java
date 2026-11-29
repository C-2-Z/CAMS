package edu.cams.service;

import edu.cams.dao.EnrollmentDAO;
import edu.cams.dao.TeachingClassDAO;
import edu.cams.util.*;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;

public final class EnrollmentService {
    private final TransactionManager transactions;
    private final TeachingClassDAO classes;
    private final EnrollmentDAO enrollments;

    public EnrollmentService(ConnectionFactory connections) {
        transactions = new TransactionManager(connections);
        classes = new TeachingClassDAO(connections);
        enrollments = new EnrollmentDAO(connections);
    }

    public void enroll(String studentNo, long classId) throws SQLException {
        String student = Checks.text(studentNo, 20, "学号");
        Checks.classId(classId);
        transactions.execute(connection -> {
            var teachingClass = requireClass(connection, classId);
            if (Jdbc.query(connection, "SELECT student_no FROM student WHERE student_no = ?", student).isEmpty()) {
                throw new BusinessException("学生不存在。");
            }
            if (!enrollments.find(connection, student, classId).isEmpty()) throw new BusinessException("不能重复选课。");
            if (enrollments.count(connection, classId) >= teachingClass.capacity()) throw new BusinessException("教学班名额已满。");
            enrollments.add(connection, student, classId);
            return null;
        });
    }

    public void withdraw(String studentNo, long classId) throws SQLException {
        String student = Checks.text(studentNo, 20, "学号");
        Checks.classId(classId);
        transactions.execute(connection -> {
            requireClass(connection, classId);
            var rows = enrollments.find(connection, student, classId);
            if (rows.isEmpty()) throw new BusinessException("未找到该学生的选课记录。");
            if (rows.get(0).get("score") != null) throw new BusinessException("已有成绩，不能退课。");
            enrollments.delete(connection, student, classId);
            return null;
        });
    }

    public void recordScore(String teacherNo, String studentNo, long classId, BigDecimal score) throws SQLException {
        String teacher = Checks.text(teacherNo, 20, "工号");
        String student = Checks.text(studentNo, 20, "学号");
        Checks.classId(classId);
        Checks.score(score);
        transactions.execute(connection -> {
            requireClass(connection, classId);
            // MySQL's project collation is case-insensitive; let the database compare identifiers consistently.
            if (Jdbc.query(connection, "SELECT class_id FROM teaching_class WHERE class_id = ? AND teacher_no = ?",
                    classId, teacher).isEmpty()) throw new BusinessException("只能录入或修改本人教学班的成绩。");
            if (enrollments.find(connection, student, classId).isEmpty()) throw new BusinessException("该学生未选此教学班。");
            enrollments.grade(connection, student, classId, score);
            return null;
        });
    }

    public void editClass(long classId, TeachingClassDAO.ClassData data) throws SQLException {
        Checks.classId(classId);
        transactions.execute(connection -> {
            requireClass(connection, classId);
            if (data.capacity() < enrollments.count(connection, classId)) {
                throw new BusinessException("容量不能低于当前选课人数。");
            }
            classes.edit(connection, classId, data);
            return null;
        });
    }

    public void deleteClass(long classId) throws SQLException {
        Checks.classId(classId);
        transactions.execute(connection -> {
            requireClass(connection, classId);
            if (enrollments.count(connection, classId) > 0) throw new BusinessException("教学班仍有选课记录，不能删除。");
            classes.delete(connection, classId);
            return null;
        });
    }

    private TeachingClassDAO.LockedClass requireClass(Connection connection, long classId) throws SQLException {
        var row = classes.lock(connection, classId);
        if (row == null) throw new BusinessException("教学班不存在。");
        return row;
    }
}
