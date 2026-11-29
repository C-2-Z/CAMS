package edu.cams;

import edu.cams.dao.*;
import edu.cams.config.DatabaseConfig;
import edu.cams.service.*;
import edu.cams.ui.ConsoleApp;
import edu.cams.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Creates its own random schema; never clears or modifies an existing application schema. */
@EnabledIfEnvironmentVariable(named = "CAMS_TEST_DB_URL", matches = ".+")
class MySqlIntegrationTest {
    private static final String SCHEMA = "cams_test_" + UUID.randomUUID().toString().replace("-", "");
    private static ConnectionFactory connections;
    private StudentDAO students;
    private TeacherDAO teachers;
    private CourseDAO courses;
    private TeachingClassDAO classes;
    private EnrollmentDAO enrollments;
    private EnrollmentService service;

    private static Connection server() throws SQLException {
        Properties p = new Properties();
        p.setProperty("user", Objects.requireNonNull(System.getenv("CAMS_TEST_DB_USER"), "CAMS_TEST_DB_USER required"));
        p.setProperty("password", Objects.requireNonNull(System.getenv("CAMS_TEST_DB_PASSWORD"), "CAMS_TEST_DB_PASSWORD required"));
        p.setProperty("connectTimeout", "5000");
        p.setProperty("socketTimeout", "15000");
        p.setProperty("characterEncoding", "UTF-8");
        return DriverManager.getConnection(System.getenv("CAMS_TEST_DB_URL"), p);
    }

    @BeforeAll static void createSchema() throws Exception {
        try (Connection c = server(); Statement s = c.createStatement()) {
            s.execute("CREATE DATABASE " + SCHEMA + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        }
        connections = () -> {
            Connection c = server();
            try { c.setCatalog(SCHEMA); return c; }
            catch (SQLException e) { c.close(); throw e; }
        };
        try (Connection c = connections.open()) { script(c, "create_tables.sql"); }
    }

    @AfterAll static void dropSchema() throws Exception {
        // Only the generated identifier above may appear in this destructive statement.
        if (!SCHEMA.matches("cams_test_[a-f0-9]{32}")) throw new IllegalStateException("Invalid test schema");
        try (Connection c = server(); Statement s = c.createStatement()) { s.execute("DROP DATABASE IF EXISTS " + SCHEMA); }
    }

    private static void script(Connection c, String name) throws Exception {
        Path file = Path.of("..", "..", "04_数据库实现", name);
        String sql = Files.readString(file, StandardCharsets.UTF_8).replaceFirst("^\\uFEFF", "")
                .replaceAll("(?m)^\\s*--.*$", "");
        try (Statement s = c.createStatement()) {
            for (String part : sql.split(";")) {
                String statement = part.strip();
                if (statement.isEmpty() || statement.toUpperCase(Locale.ROOT).startsWith("CREATE DATABASE")
                        || statement.toUpperCase(Locale.ROOT).startsWith("USE ")) continue;
                s.execute(statement);
            }
        }
    }

    @BeforeEach void reset() throws Exception {
        try (Connection c = connections.open(); Statement s = c.createStatement()) {
            for (String table : List.of("enrollment", "teaching_class", "course", "teacher", "student")) {
                s.executeUpdate("DELETE FROM " + table);
            }
            script(c, "insert_data.sql");
        }
        students = new StudentDAO(connections);
        teachers = new TeacherDAO(connections);
        courses = new CourseDAO(connections);
        classes = new TeachingClassDAO(connections);
        enrollments = new EnrollmentDAO(connections);
        service = new EnrollmentService(connections);
    }

    @Test void studentCrudUsesParameters() throws Exception {
        assertEquals(1, students.add("S099", "O'Connor 张", 2026));
        assertEquals("O'Connor 张", students.find("S099").get(0).get("student_name"));
        assertTrue(students.find("' OR '1'='1").isEmpty());
        assertEquals(1, students.edit("S099", "修改后", 2025));
        assertEquals("修改后", students.find("S099").get(0).get("student_name"));
        assertEquals(1, students.delete("S099"));
        assertTrue(students.find("S099").isEmpty());
    }

    @Test void dbUtilConnectsToCustomHostPortAndSchema() throws Exception {
        String original = System.getenv("CAMS_TEST_DB_URL");
        int query = original.indexOf('?');
        String options = query < 0 ? "" : original.substring(query);
        int path = original.indexOf('/', "jdbc:mysql://".length());
        assertTrue(path > 0, "测试 URL 应在主机后包含 /");
        String customUrl = original.substring(0, path + 1) + SCHEMA + options;
        var config = new DatabaseConfig(customUrl, System.getenv("CAMS_TEST_DB_USER"),
                System.getenv("CAMS_TEST_DB_PASSWORD"), 2500, 5000);
        try (Connection c = new DBUtil(config).open()) {
            assertEquals(SCHEMA, c.getCatalog());
            assertEquals(10, ((Number) Jdbc.query(c, "SELECT COUNT(*) AS n FROM student").get(0).get("n")).intValue());
        }
    }

    @Test void duplicateAndForeignKeyConstraintsAreHandled() throws Exception {
        assertEquals(1062, assertThrows(SQLException.class, () -> students.add("S001", "重复", 2026)).getErrorCode());
        assertEquals(1451, assertThrows(SQLException.class, () -> students.delete("S001")).getErrorCode());
        assertEquals(0, students.edit("missing", "不存在", 2026));
    }

    @Test void teacherAndCourseCrud() throws Exception {
        teachers.add("T099", "新教师");
        teachers.edit("T099", "改名教师");
        assertEquals("改名教师", teachers.find("T099").get(0).get("teacher_name"));
        assertEquals(1, teachers.delete("T099"));
        courses.add("C099", "新课程", new BigDecimal("2.5"));
        courses.edit("C099", "改名课程", new BigDecimal("3.0"));
        assertEquals("改名课程", courses.find("C099").get(0).get("course_name"));
        assertEquals(1, courses.delete("C099"));
    }

    @Test void enrollAndWithdrawCommit() throws Exception {
        service.enroll("S010", 2);
        assertEquals(1, enrollments.forStudent("S010", "2026-1").size());
        service.withdraw("S010", 2);
        assertTrue(enrollments.forStudent("S010", null).isEmpty());
    }

    @Test void fullClassAndDuplicateEnrollmentLeaveDataUnchanged() throws Exception {
        assertThrows(BusinessException.class, () -> service.enroll("S004", 1));
        assertThrows(BusinessException.class, () -> service.enroll("S001", 1));
        try (Connection c = connections.open()) { assertEquals(3, enrollments.count(c, 1)); }
    }

    @Test void missingStudentAndClassAreRejected() {
        assertThrows(BusinessException.class, () -> service.enroll("missing", 2));
        assertThrows(BusinessException.class, () -> service.enroll("S010", 4294967295L));
    }

    @Test void scoresRespectTeacherScopeAndZeroIsNotNull() throws Exception {
        assertThrows(BusinessException.class, () -> service.recordScore("T002", "S003", 1, BigDecimal.ZERO));
        service.recordScore("t001", "S003", 1, BigDecimal.ZERO);
        try (Connection c = connections.open()) {
            assertEquals(0, ((BigDecimal) enrollments.find(c, "S003", 1).get(0).get("score")).compareTo(BigDecimal.ZERO));
        }
        assertThrows(BusinessException.class, () -> service.withdraw("S003", 1));
        assertThrows(IllegalArgumentException.class, () -> service.recordScore("T001", "S003", 1, new BigDecimal("100.01")));
    }

    @Test void capacityCannotFallBelowEnrollment() throws Exception {
        assertThrows(BusinessException.class, () -> service.editClass(1,
                new TeachingClassDAO.ClassData("C001", "T001", "2026-1", 1, 2)));
        service.editClass(1, new TeachingClassDAO.ClassData("C001", "T001", "2026-1", 1, 4));
        try (Connection c = connections.open()) { assertEquals(4, classes.lock(c, 1).capacity()); }
    }

    @Test void classCreationUpdatesAndDeletion() throws Exception {
        classes.add(new TeachingClassDAO.ClassData("C010", "T001", "2027-1", 1, 20));
        long id = ((Number) classes.list("2027-1", null).get(0).get("class_id")).longValue();
        service.editClass(id, new TeachingClassDAO.ClassData("C010", "T002", "2027-1", 1, 30));
        service.deleteClass(id);
        assertTrue(classes.list("2027-1", null).isEmpty());
        assertThrows(BusinessException.class, () -> service.deleteClass(1));
    }

    @Test void joinedReportsPreserveEmptyClassesAndUnscoredValues() throws Exception {
        var stats = enrollments.statistics("2026-1");
        var empty = stats.stream().filter(r -> ((Number) r.get("class_id")).longValue() == 9).findFirst().orElseThrow();
        assertEquals(0, ((Number) empty.get("enrolled_count")).intValue());
        assertNull(empty.get("average_score"));
        assertNull(empty.get("pass_percent"));
        var zero = stats.stream().filter(r -> ((Number) r.get("class_id")).longValue() == 6).findFirst().orElseThrow();
        assertEquals(1, ((Number) zero.get("graded_count")).intValue());
        assertEquals(0, ((BigDecimal) zero.get("average_score")).compareTo(BigDecimal.ZERO));
        assertEquals(0, ((BigDecimal) zero.get("pass_percent")).compareTo(BigDecimal.ZERO));
        assertEquals(3, enrollments.forStudent("S001", null).size());
        assertTrue(enrollments.roster("T002", 1).isEmpty());
        assertEquals(3, enrollments.roster("T001", 1).size());
    }

    @Test void exceptionAfterWritingReallyRollsBack() throws Exception {
        assertThrows(SQLException.class, () -> new TransactionManager(connections).execute(c -> {
            Jdbc.update(c, "INSERT INTO student (student_no, student_name, admission_year) VALUES (?, ?, ?)",
                    "ROLLBACK", "回滚测试", 2026);
            Jdbc.update(c, "INSERT INTO student (student_no, student_name, admission_year) VALUES (?, ?, ?)",
                    "S001", "制造重复主键", 2026);
            return null;
        }));
        assertTrue(students.find("ROLLBACK").isEmpty());
    }

    @Test void concurrentLastSeatHasExactlyOneWinner() throws Exception {
        service.editClass(2, new TeachingClassDAO.ClassData("C002", "T002", "2026-1", 1, 3));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (String student : List.of("S009", "S010")) {
                results.add(executor.submit(() -> {
                    start.await();
                    try { service.enroll(student, 2); return true; }
                    catch (BusinessException full) { return false; }
                }));
            }
            start.countDown();
            int winners = 0;
            for (var future : results) if (future.get(20, TimeUnit.SECONDS)) winners++;
            assertEquals(1, winners);
            try (Connection c = connections.open()) { assertEquals(3, enrollments.count(c, 2)); }
        } finally { executor.shutdownNow(); }
    }

    @Test void consoleRecoversFromBadInputAndDatabaseErrors() throws Exception {
        String commands = "1\n1\n3\nS001\n重复\n2026\n3\nBAD\n姓名\nnot-a-year\n2\nS001\n0\n0\n0\n";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ConsoleApp(connections, new BufferedReader(new StringReader(commands)),
                new PrintStream(output, true, StandardCharsets.UTF_8)).run();
        String text = output.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("记录重复"));
        assertTrue(text.contains("输入无效"));
        assertTrue(text.contains("林青"));
        assertTrue(text.contains("已退出"));
    }
}
