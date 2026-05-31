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
    private static Connection conn;

    //
    public void setSqlListener(Consumer<String> sqlListener) { // SQL sorgularını dinler ve GUI'ye iletir.
        this.sqlListener = sqlListener;
    }

    public Connection connect() throws SQLException { // Bağlantı yoksa açar, varsa mevcut olanı döner. performansı
                                                      // artırır
        if (conn == null || conn.isClosed()) {
            conn = DriverManager.getConnection(URL); // program sonlandıgında otomatik baglantıyı kapatır
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    if (conn != null && !conn.isClosed()) {
                        conn.close();
                    }
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }));
        }
        return conn;
    }

    public void executeSql(String sql) throws SQLException { // Basit SQL komutlarını calıstırır
        System.out.println("SQL: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);
        Connection c = connect();
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    public int executeInsert(String sql, List<Object> prm) throws SQLException { // INSERT çalıştırır ve eklenen
                                                                                 // satırın id'sini döner. Bu id
                                                                                 // child tablolara foreign key
                                                                                 // olarak verilir.
        System.out.println("SQL: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);
        Connection c = connect();
        try (PreparedStatement pst = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            for (int i = 0; i < prm.size(); i++) {
                pst.setObject(i + 1, prm.get(i));
            }

            pst.executeUpdate();

            try (ResultSet res = pst.getGeneratedKeys()) {
                if (res.next()) {
                    return res.getInt(1);
                }
            }
        }
        return -1;
    }

    public List<String> getAllTables() throws SQLException {
        List<String> tbls = new ArrayList<>();
        String sql = "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'";
        Connection c = connect();
        try (Statement st = c.createStatement();
                ResultSet res = st.executeQuery(sql)) {
            while (res.next()) {
                tbls.add(res.getString("name"));
            }
        }
        return tbls;
    }

    public void resetDatabase() throws SQLException { // Veritabanını temizler
        List<String> tbls = getAllTables();
        Connection c = connect();
        try (Statement st = c.createStatement()) {
            for (String tbl : tbls) {
                st.execute("DROP TABLE IF EXISTS " + tbl);
            }
        }
    }

    public TableData getTableData(String tblName) throws SQLException { // Tablo içeriğini okur ve döndürür
        TableData td = new TableData();
        String sql = "SELECT * FROM " + tblName;

        Connection c = connect();
        try (Statement st = c.createStatement();
                ResultSet res = st.executeQuery(sql)) {

            ResultSetMetaData meta = res.getMetaData();
            int colCnt = meta.getColumnCount();

            for (int i = 1; i <= colCnt; i++) {
                td.columns.add(meta.getColumnName(i));
            }

            while (res.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= colCnt; i++) {
                    row.add(res.getObject(i));
                }
                td.rows.add(row);
            }
        }
        return td;
    }

    public TableData executeQuery(String sql) throws SQLException { // Genel sorgu çalıştırır (SELECT, JOIN vb.)
        System.out.println("SQL QUERY: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);

        TableData td = new TableData();
        Connection c = connect();
        try (Statement st = c.createStatement();
                ResultSet res = st.executeQuery(sql)) {

            ResultSetMetaData meta = res.getMetaData();
            int colCnt = meta.getColumnCount();

            for (int i = 1; i <= colCnt; i++) {
                td.columns.add(meta.getColumnName(i));
            }

            while (res.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= colCnt; i++) {
                    row.add(res.getObject(i));
                }
                td.rows.add(row);
            }
        }
        return td;
    }

    public int executeUpdate(String sql) throws SQLException { // UPDATE, DELETE sorgularını çalıştırır.
        System.out.println("SQL UPDATE: " + sql);
        if (sqlListener != null)
            sqlListener.accept(sql);

        Connection c = connect();
        try (Statement st = c.createStatement()) {
            return st.executeUpdate(sql);
        }
    }

    public static class TableData {
        public List<String> columns = new ArrayList<>();
        public List<List<Object>> rows = new ArrayList<>();
    }
}
