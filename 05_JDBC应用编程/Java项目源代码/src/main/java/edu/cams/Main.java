package edu.cams;

import edu.cams.config.DatabaseConfig;
import edu.cams.ui.ConsoleApp;
import edu.cams.util.*;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        Charset terminal = System.console() == null ? StandardCharsets.UTF_8 : System.console().charset();
        System.setOut(new PrintStream(System.out, true, terminal));
        System.setErr(new PrintStream(System.err, true, terminal));
        int exit = run(args);
        if (exit != 0) System.exit(exit);
    }

    static int run(String[] args) {
        Path config = null;
        boolean checkOnly = false;
        try {
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--help", "-h" -> {
                        System.out.println("用法：java -jar target/cams-jdbc.jar [--config 配置文件] [--check]");
                        System.out.println("--check 仅检查连接及表结构，不写入数据库。配置方法见 README.md。");
                        return 0;
                    }
                    case "--check" -> checkOnly = true;
                    case "--config" -> {
                        if (config != null || i + 1 >= args.length || args[i + 1].startsWith("--")) {
                            throw new IllegalArgumentException("--config 需要一个配置文件路径，且只能指定一次。");
                        }
                        config = Path.of(args[++i]);
                    }
                    default -> throw new IllegalArgumentException("启动参数无效。使用 --help 查看用法。");
                }
            }
            DBUtil database = new DBUtil(DatabaseConfig.load(config));
            try (Connection connection = database.open()) {
                // Explicit column checks report schema mismatch before entering the menus.
                Jdbc.query(connection, "SELECT student_no, student_name, admission_year FROM student LIMIT 0");
                Jdbc.query(connection, "SELECT teacher_no, teacher_name FROM teacher LIMIT 0");
                Jdbc.query(connection, "SELECT course_no, course_name, credits FROM course LIMIT 0");
                Jdbc.query(connection, "SELECT class_id, course_no, teacher_no, term_code, section_no, capacity FROM teaching_class LIMIT 0");
                Jdbc.query(connection, "SELECT student_no, class_id, enrolled_at, score FROM enrollment LIMIT 0");
                System.out.println("数据库连接及表结构检查通过。");
            }
            if (!checkOnly) {
                Charset terminal = System.console() == null ? StandardCharsets.UTF_8 : System.console().charset();
                new ConsoleApp(database, new BufferedReader(new InputStreamReader(System.in, terminal)), System.out).run();
            }
            return 0;
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            return 2;
        } catch (SQLException e) {
            System.err.println(SqlErrors.describe(e));
            return 1;
        } catch (IOException e) {
            System.err.println("无法读取配置文件或终端输入，请检查文件权限、编码与输入流。");
            return 2;
        }
    }
}
