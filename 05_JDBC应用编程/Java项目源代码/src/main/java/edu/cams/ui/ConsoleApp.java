package edu.cams.ui;

import edu.cams.dao.*;
import edu.cams.service.BusinessException;
import edu.cams.service.EnrollmentService;
import edu.cams.util.ConnectionFactory;
import edu.cams.util.SqlErrors;
import java.io.*;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class ConsoleApp {
    private final BufferedReader input;
    private final PrintStream out;
    private final StudentDAO students;
    private final TeacherDAO teachers;
    private final CourseDAO courses;
    private final TeachingClassDAO classes;
    private final EnrollmentDAO enrollments;
    private final EnrollmentService service;

    public ConsoleApp(ConnectionFactory connections, BufferedReader input, PrintStream out) {
        this.input = input;
        this.out = out;
        students = new StudentDAO(connections);
        teachers = new TeacherDAO(connections);
        courses = new CourseDAO(connections);
        classes = new TeachingClassDAO(connections);
        enrollments = new EnrollmentDAO(connections);
        service = new EnrollmentService(connections);
    }

    public void run() throws IOException {
        out.println("CAMS 高校教学管理系统");
        out.println("课程演示模式：按学号/工号选择身份，未实现口令认证。");
        try {
            while (true) {
                out.println("\n主菜单：1 教务管理员 | 2 学生 | 3 教师 | 0 退出");
                switch (read("选择")) {
                    case "1" -> admin();
                    case "2" -> safely(() -> {
                        String no = read("学号");
                        if (students.find(no).isEmpty()) throw new BusinessException("学生不存在。");
                        student(no);
                    });
                    case "3" -> safely(() -> {
                        String no = read("工号");
                        if (teachers.find(no).isEmpty()) throw new BusinessException("教师不存在。");
                        teacher(no);
                    });
                    case "0" -> { out.println("已退出。"); return; }
                    default -> invalidChoice();
                }
            }
        } catch (EOFException end) {
            out.println("\n输入结束，已退出。");
        }
    }

    private void admin() throws IOException {
        while (true) {
            out.println("\n教务菜单：1 学生管理 | 2 教师管理 | 3 课程管理 | 4 教学班管理 | 5 学期统计 | 6 学生选课成绩 | 0 返回");
            switch (read("选择")) {
                case "1" -> studentAdmin();
                case "2" -> teacherAdmin();
                case "3" -> courseAdmin();
                case "4" -> classAdmin();
                case "5" -> safely(() -> show(enrollments.statistics(optionalTerm())));
                case "6" -> safely(() -> show(enrollments.forStudent(read("学号"), optionalTerm())));
                case "0" -> { return; }
                default -> invalidChoice();
            }
        }
    }

    private void studentAdmin() throws IOException {
        while (true) {
            out.println("\n学生管理：1 列表/按入学年查询 | 2 按学号查询 | 3 添加 | 4 修改 | 5 删除 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> {
                        String year = read("入学年（留空查询全部）");
                        show(students.list(year.isEmpty() ? null : Integer.valueOf(year)));
                    }
                    case "2" -> show(students.find(read("学号")));
                    case "3" -> changed(students.add(read("学号"), read("姓名"), integer("入学年")));
                    case "4" -> changed(students.edit(read("学号"), read("新姓名"), integer("新入学年")));
                    case "5" -> {
                        String no = read("待删除学号");
                        if (confirm()) changed(students.delete(no));
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private void teacherAdmin() throws IOException {
        while (true) {
            out.println("\n教师管理：1 列表 | 2 按工号查询 | 3 添加 | 4 修改 | 5 删除 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> show(teachers.list());
                    case "2" -> show(teachers.find(read("工号")));
                    case "3" -> changed(teachers.add(read("工号"), read("姓名")));
                    case "4" -> changed(teachers.edit(read("工号"), read("新姓名")));
                    case "5" -> {
                        String no = read("待删除工号");
                        if (confirm()) changed(teachers.delete(no));
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private void courseAdmin() throws IOException {
        while (true) {
            out.println("\n课程管理：1 列表 | 2 按编号查询 | 3 添加 | 4 修改 | 5 删除 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> show(courses.list());
                    case "2" -> show(courses.find(read("课程编号")));
                    case "3" -> changed(courses.add(read("课程编号"), read("课程名"), decimal("学分")));
                    case "4" -> changed(courses.edit(read("课程编号"), read("新课程名"), decimal("新学分")));
                    case "5" -> {
                        String no = read("待删除课程编号");
                        if (confirm()) changed(courses.delete(no));
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private void classAdmin() throws IOException {
        while (true) {
            out.println("\n教学班管理：1 按学期查询 | 2 开班 | 3 修改（含容量） | 4 删除 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> show(classes.list(optionalTerm(), null));
                    case "2" -> changed(classes.add(classData()));
                    case "3" -> {
                        long id = classId();
                        service.editClass(id, classData());
                        out.println("教学班修改成功。");
                    }
                    case "4" -> {
                        long id = classId();
                        if (confirm()) {
                            service.deleteClass(id);
                            out.println("教学班删除成功。");
                        }
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private void student(String studentNo) throws IOException {
        while (true) {
            out.println("\n学生 " + studentNo + "：1 可选教学班 | 2 本人选课及成绩 | 3 选课 | 4 退课 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> show(classes.list(optionalTerm(), null));
                    case "2" -> show(enrollments.forStudent(studentNo, optionalTerm()));
                    case "3" -> {
                        service.enroll(studentNo, classId());
                        out.println("选课成功，事务已提交。");
                    }
                    case "4" -> {
                        long id = classId();
                        if (confirm()) {
                            service.withdraw(studentNo, id);
                            out.println("退课成功，事务已提交。");
                        }
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private void teacher(String teacherNo) throws IOException {
        while (true) {
            out.println("\n教师 " + teacherNo + "：1 本人教学班 | 2 班级名单 | 3 录入/修改成绩 | 0 返回");
            String choice = read("选择");
            if (choice.equals("0")) return;
            safely(() -> {
                switch (choice) {
                    case "1" -> show(classes.list(optionalTerm(), teacherNo));
                    case "2" -> show(enrollments.roster(teacherNo, classId()));
                    case "3" -> {
                        long id = classId();
                        String studentNo = read("学号");
                        service.recordScore(teacherNo, studentNo, id, decimal("成绩"));
                        out.println("成绩保存成功，事务已提交。");
                    }
                    default -> invalidChoice();
                }
            });
        }
    }

    private TeachingClassDAO.ClassData classData() throws IOException {
        return new TeachingClassDAO.ClassData(read("课程编号"), read("任课教师工号"),
                read("学期（YYYY-1 或 YYYY-2）"), integer("班序号"), integer("容量"));
    }

    private String optionalTerm() throws IOException {
        String value = read("学期（YYYY-1 或 YYYY-2，留空查询全部）");
        return value.isEmpty() ? null : value;
    }

    private String read(String prompt) throws IOException {
        out.print(prompt + "> ");
        out.flush();
        String value = input.readLine();
        if (value == null) throw new EOFException();
        return value.strip();
    }

    private int integer(String prompt) throws IOException { return Integer.parseInt(read(prompt)); }
    private long classId() throws IOException { return Long.parseLong(read("教学班 ID")); }
    private BigDecimal decimal(String prompt) throws IOException { return new BigDecimal(read(prompt)); }

    private boolean confirm() throws IOException {
        boolean confirmed = read("确认操作请输入 YES，其他输入取消").equals("YES");
        if (!confirmed) out.println("已取消。");
        return confirmed;
    }

    private void changed(int rows) {
        out.println(rows > 0 ? "操作成功，影响行数：" + rows : "未找到指定记录。");
    }

    private void invalidChoice() { out.println("菜单选项无效，请重新选择。"); }

    private void show(List<Map<String, Object>> rows) {
        if (rows.isEmpty()) { out.println("没有符合条件的记录。"); return; }
        int index = 0;
        for (var row : rows) {
            out.println("--- 记录 " + ++index + " ---");
            row.forEach((key, value) -> out.println(label(key) + ": " + (value == null ? "未录入/无数据" : value)));
        }
        out.println("共 " + rows.size() + " 条记录。");
    }

    private String label(String key) {
        return switch (key) {
            case "student_no" -> "学号";
            case "student_name" -> "学生姓名";
            case "admission_year" -> "入学年";
            case "teacher_no" -> "工号";
            case "teacher_name" -> "教师姓名";
            case "course_no" -> "课程编号";
            case "course_name" -> "课程名称";
            case "credits" -> "学分";
            case "class_id" -> "教学班 ID";
            case "term_code" -> "学期";
            case "section_no" -> "班序号";
            case "capacity" -> "容量";
            case "enrolled_count" -> "已选人数";
            case "seats_left" -> "剩余名额";
            case "enrolled_at" -> "选课时间";
            case "score" -> "成绩";
            case "graded_count" -> "已评分人数";
            case "average_score" -> "平均分";
            case "pass_percent" -> "及格率（%）";
            default -> key;
        };
    }

    @FunctionalInterface
    private interface Action { void run() throws SQLException, IOException; }

    private void safely(Action action) throws IOException {
        try {
            action.run();
        } catch (NumberFormatException e) {
            out.println("输入无效，请填写有效且未超出范围的数字。");
        } catch (IllegalArgumentException | BusinessException e) {
            out.println(e.getMessage());
        } catch (SQLException e) {
            out.println(SqlErrors.describe(e));
        }
    }
}
