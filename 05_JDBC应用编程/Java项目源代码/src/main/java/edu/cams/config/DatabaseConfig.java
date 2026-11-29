package edu.cams.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

/** Secrets stay outside the source tree and the packaged JAR. */
public record DatabaseConfig(String url, String user, String password,
                             int connectTimeout, int socketTimeout) {
    public static DatabaseConfig load(Path explicitFile) throws IOException {
        Map<String, String> env = System.getenv();
        String configuredPath = env.get("CAMS_CONFIG");
        Path path = explicitFile != null ? explicitFile
                : configuredPath != null && !configuredPath.isBlank() ? Path.of(configuredPath)
                : Path.of("config", "db.properties");
        boolean required = explicitFile != null || configuredPath != null && !configuredPath.isBlank();
        return read(path, required, env);
    }

    // Package-private to test precedence without changing process environment variables.
    static DatabaseConfig read(Path file, boolean required, Map<String, String> env) throws IOException {
        Properties properties = new Properties();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } else if (required) {
            throw new IllegalArgumentException("指定的数据库配置文件不存在，请检查 --config 或 CAMS_CONFIG。");
        }
        String url = value(env, properties, "CAMS_DB_URL", "db.url", null);
        String user = value(env, properties, "CAMS_DB_USER", "db.user", null);
        String password = value(env, properties, "CAMS_DB_PASSWORD", "db.password", null);
        if (url == null || url.isBlank() || user == null || user.isBlank() || password == null) {
            throw new IllegalArgumentException("缺少数据库配置。请设置 CAMS_DB_URL、CAMS_DB_USER、CAMS_DB_PASSWORD，"
                    + "或复制 config/db.properties.example 为 config/db.properties 后填写。");
        }
        url = url.strip();
        // Keep credentials out of URLs, logs and exception messages. Explicit empty passwords are allowed.
        if (!url.startsWith("jdbc:mysql://") || url.indexOf('@') >= 0
                || url.matches("(?is).*[?&](user|username|password|password[123])=.*")
                || url.indexOf('\n') >= 0 || url.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("请使用 jdbc:mysql://主机:端口/数据库 格式，账号和密码须分别配置。");
        }
        String databasePart = url.substring("jdbc:mysql://".length()).split("\\?", 2)[0];
        int slash = databasePart.indexOf('/');
        if (slash <= 0 || slash == databasePart.length() - 1) {
            throw new IllegalArgumentException("JDBC URL 必须指定服务器和数据库名。");
        }
        return new DatabaseConfig(url, user.strip(), password,
                positiveInt(value(env, properties, "CAMS_DB_CONNECT_TIMEOUT", "db.connectTimeout", "5000")),
                positiveInt(value(env, properties, "CAMS_DB_SOCKET_TIMEOUT", "db.socketTimeout", "15000")));
    }

    private static String value(Map<String, String> env, Properties p, String name, String key, String fallback) {
        return env.containsKey(name) ? env.get(name) : p.getProperty(key, fallback);
    }

    private static int positiveInt(String value) {
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed > 0) return parsed;
        } catch (NumberFormatException ignored) {
            // Use a message without echoing configuration values.
        }
        throw new IllegalArgumentException("连接和读取超时必须为正整数，单位为毫秒。");
    }

    @Override
    public String toString() {
        return "DatabaseConfig[connection details hidden]";
    }
}
