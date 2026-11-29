package edu.cams.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseConfigTest {
    @TempDir Path directory;

    private Map<String, String> environment() {
        return new HashMap<>(Map.of("CAMS_DB_URL", "jdbc:mysql://db.example.test:4406/team_db?sslMode=VERIFY_IDENTITY",
                "CAMS_DB_USER", "course_user", "CAMS_DB_PASSWORD", "secret = 密码\\value"));
    }

    @Test void environmentWorksWithoutLocalFile() throws Exception {
        var config = DatabaseConfig.read(directory.resolve("absent"), false, environment());
        assertTrue(config.url().contains("4406/team_db"));
        assertEquals("course_user", config.user());
        assertEquals("secret = 密码\\value", config.password());
        assertEquals(5000, config.connectTimeout());
        assertFalse(config.toString().contains("secret"));
        assertFalse(config.toString().contains("example.test"));
    }

    @Test void utf8FileAndEnvironmentOverridesAreSupported() throws Exception {
        Path file = directory.resolve("db.properties");
        Files.writeString(file, "db.url=jdbc:mysql://local:3307/custom\ndb.user=文件用户\ndb.password=fileSecret\n"
                + "db.connectTimeout=1200\ndb.socketTimeout=2300\n");
        var config = DatabaseConfig.read(file, true, Map.of("CAMS_DB_PASSWORD", "override"));
        assertEquals("文件用户", config.user());
        assertEquals("override", config.password());
        assertEquals(1200, config.connectTimeout());
        assertEquals(2300, config.socketTimeout());
    }

    @Test void explicitMissingFileIsAnErrorEvenWithEnvironment() {
        assertThrows(IllegalArgumentException.class,
                () -> DatabaseConfig.read(directory.resolve("absent"), true, environment()));
    }

    @Test void credentialsHaveNoImplicitDefaults() {
        var env = environment();
        env.remove("CAMS_DB_PASSWORD");
        assertThrows(IllegalArgumentException.class, () -> DatabaseConfig.read(directory.resolve("absent"), false, env));
    }

    @Test void explicitlyEmptyPasswordIsPreserved() throws Exception {
        var env = environment();
        env.put("CAMS_DB_PASSWORD", "");
        assertEquals("", DatabaseConfig.read(directory.resolve("absent"), false, env).password());
    }

    @Test void badUrlsAndUnboundedTimeoutsAreRejected() {
        for (String url : new String[]{"jdbc:postgresql://server/db", "jdbc:mysql://server/",
                "jdbc:mysql://server/db?password=secret", "jdbc:mysql://user:secret@server/db"}) {
            var env = environment();
            env.put("CAMS_DB_URL", url);
            assertThrows(IllegalArgumentException.class, () -> DatabaseConfig.read(directory.resolve("absent"), false, env));
        }
        var env = environment();
        env.put("CAMS_DB_SOCKET_TIMEOUT", "0");
        assertThrows(IllegalArgumentException.class, () -> DatabaseConfig.read(directory.resolve("absent"), false, env));
    }
}
