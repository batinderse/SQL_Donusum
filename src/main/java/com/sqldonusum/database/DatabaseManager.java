package com.sqldonusum.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class DatabaseManager {
    private static final String URL = "jdbc:sqlite:dynamic_data.db";
    private Consumer<String> sqlListener;
    private static Connection connection;

    //
    public void setSqlListener(Consumer<String> sqlListener) { // SQL sorgularını dinler ve GUI'ye iletir.
        this.sqlListener = sqlListener;
    }

    public Connection connect() throws SQLException { // Bağlantı yoksa açar, varsa mevcut olanı döner.
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection(URL); // program sonlandıgında baglantıyı kapatır
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    if (connection != null && !connection.isClosed()) { // baglantı acık mı kontrol eder.
                        connection.close();
                    }
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }));
        }
        return connection;
    }

    public void executeSql(String sql) throws SQLException { // Basit SQL komutlarını calıstırır
        System.out.println("SQL: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);
        Connection conn = connect();
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    public int executeInsert(String sql, List<Object> params) throws SQLException { // INSERT çalıştırır ve eklenen
                                                                                    // satırın id'sini döner. Bu id
                                                                                    // child tablolara foreign key
                                                                                    // olarak verilir.
        System.out.println("SQL: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);
        Connection conn = connect();
        try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            for (int i = 0; i < params.size(); i++) {
                pstmt.setObject(i + 1, params.get(i));
            }

            pstmt.executeUpdate();

            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return -1;
    }

    public List<String> getAllTables() throws SQLException {
        List<String> tables = new ArrayList<>();
        String sql = "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'";
        Connection conn = connect();
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                tables.add(rs.getString("name"));
            }
        }
        return tables;
    }

    public void resetDatabase() throws SQLException { // Veritabanını temizler
        List<String> tables = getAllTables();
        Connection conn = connect();
        try (Statement stmt = conn.createStatement()) {
            for (String table : tables) {
                stmt.execute("DROP TABLE IF EXISTS " + table);
            }
        }
    }

    public TableData getTableData(String tableName) throws SQLException {
        TableData data = new TableData();
        String sql = "SELECT * FROM " + tableName;

        Connection conn = connect();
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {

            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();

            for (int i = 1; i <= columnCount; i++) {
                data.columns.add(meta.getColumnName(i));
            }

            while (rs.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= columnCount; i++) {
                    row.add(rs.getObject(i));
                }
                data.rows.add(row);
            }
        }
        return data;
    }

    public TableData executeQuery(String sql) throws SQLException { // Genel sorgu çalıştırır (SELECT, JOIN vb.)
        System.out.println("SQL QUERY: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);

        TableData data = new TableData();
        Connection conn = connect();
        try (Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {

            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();

            for (int i = 1; i <= columnCount; i++) {
                data.columns.add(meta.getColumnName(i));
            }

            while (rs.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= columnCount; i++) {
                    row.add(rs.getObject(i));
                }
                data.rows.add(row);
            }
        }
        return data;
    }

    public int executeUpdate(String sql) throws SQLException { // UPDATE, DELETE sorgularını çalıştırır.
        System.out.println("SQL UPDATE: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);

        Connection conn = connect();
        try (Statement stmt = conn.createStatement()) {
            return stmt.executeUpdate(sql);
        }
    }

    public static class TableData {
        public List<String> columns = new ArrayList<>();
        public List<List<Object>> rows = new ArrayList<>();
    }
}
