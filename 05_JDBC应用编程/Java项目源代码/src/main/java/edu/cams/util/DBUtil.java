package edu.cams.util;

import edu.cams.config.DatabaseConfig;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class DBUtil implements ConnectionFactory {
    private final DatabaseConfig config;

    public DBUtil(DatabaseConfig config) {
        this.config = config;
    }

    @Override
    public Connection open() throws SQLException {
        Properties properties = new Properties();
        properties.setProperty("user", config.user());
        properties.setProperty("password", config.password());
        properties.setProperty("characterEncoding", "UTF-8");
        properties.setProperty("connectTimeout", Integer.toString(config.connectTimeout()));
        properties.setProperty("socketTimeout", Integer.toString(config.socketTimeout()));
        return DriverManager.getConnection(config.url(), properties);
    }
}
