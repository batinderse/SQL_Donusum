package com.sqldonusum.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.sqldonusum.database.DatabaseManager;
import com.sqldonusum.engine.TableSchema;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JsonToSqlConverter {

    private DatabaseManager dbMgr;
    private Map<String, TableSchema> schs;

    public JsonToSqlConverter() {
        this.dbMgr = new DatabaseManager();
        this.schs = new HashMap<>();
    }

    public void processAndInsert(String rootTbl, JsonElement rootEl) throws SQLException {
        schs.clear();

        // şemayı keşfet
        discoverSchema(rootTbl, rootEl, null);

        // tabloları oluştur
        for (TableSchema sch : schs.values()) {
            dbMgr.executeSql(sch.generateCreateTableSql());
        }

        // Verileri ekle
        java.sql.Connection conn = dbMgr.connect();
        boolean autoC = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            if (rootEl.isJsonArray()) {
                JsonArray arr = rootEl.getAsJsonArray();
                for (JsonElement el : arr) {
                    insertData(rootTbl, el, -1);
                }
            } else if (rootEl.isJsonObject()) {
                insertData(rootTbl, rootEl, -1);
            }
            conn.commit(); // işlemleri kaydeder
        } catch (SQLException e) {
            conn.rollback(); // hata olursa geri alır
            throw e;
        } finally {
            conn.setAutoCommit(autoC); // işlemleri geri alır
        }
    }

    private void discoverSchema(String tblName, JsonElement el, String fk) {
        TableSchema sch = schs.get(tblName);
        if (sch == null) {
            sch = new TableSchema(tblName);
            if (fk != null) {
                sch.setForeignKeyColumn(fk); // foreign key sütunu belirler
            } // JSON'u gezerek hangi tablolar ve kolonlar gerektiğini bulur. Array görünce
              // kendi kendini tekrar çağırır (recursive).
            schs.put(tblName, sch);
        }

        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            discoverObjectSchema(sch, o, "", 0);
        } else if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement item : arr) {
                discoverSchema(tblName, item, fk);
            }
        } else if (el.isJsonPrimitive() || el.isJsonNull()) {
            sch.addColumn("value", determineSqlType(el));
        }
    }

    private void discoverObjectSchema(TableSchema sch, JsonObject o, String pfx, int depth) {
        for (Map.Entry<String, JsonElement> entry : o.entrySet()) {
            String k = entry.getKey();
            if (k.equalsIgnoreCase("id")) { // id kolonunu orijinal_id olarak değiştirir
                k = "orijinal_id";
            }
            JsonElement v = entry.getValue();
            String colName = pfx.isEmpty() ? k : pfx + "_" + k;

            if (v.isJsonPrimitive() || v.isJsonNull()) { // eğer ilkel veri ise
                sch.addColumn(colName, determineSqlType(v));
            } else if (v.isJsonObject()) { // yoksa obje ise
                if (depth >= 1) {
                    // derin nested object (2+ katman) -> alt tablo oluştur
                    String childTbl = sch.getTableName() + "_" + k;
                    discoverSchema(childTbl, v, sch.getTableName() + "_id");
                } else {
                    // iç içe objeleri düzleştirir
                    discoverObjectSchema(sch, v.getAsJsonObject(), colName, depth + 1);
                }
            } else if (v.isJsonArray()) { // yoksa array ise
                // alt tablo oluşturur
                String childTbl = sch.getTableName() + "_" + k;
                discoverSchema(childTbl, v, sch.getTableName() + "_id");
            }
        }
    }

    private String determineSqlType(JsonElement el) {
        if (el.isJsonNull()) {
            return "VARCHAR"; // veritabanında veri yoksa VARCHAR olarak ayarlar
        }
        JsonPrimitive p = el.getAsJsonPrimitive();
        if (p.isNumber()) {
            String numStr = p.getAsString();
            if (numStr.contains(".")) {
                return "REAL";
            } else {
                return "INTEGER";
            }
        } else if (p.isBoolean()) {
            return "INTEGER"; // sqlite boolean desteklemediği için int olarak ayarlar
        }
        return "VARCHAR"; // sayı veya boolean değilse string olarak ayarlar
    }

    private void insertData(String tblName, JsonElement el, int pId) throws SQLException {
        TableSchema sch = schs.get(tblName); // tablo şeması

        if (el.isJsonObject()) { // eğer obje ise
            JsonObject o = el.getAsJsonObject();
            Map<String, Object> flat = new HashMap<>();
            Map<String, JsonElement> children = new HashMap<>();

            flattenForInsert(o, "", flat, children, 0); // verileri düzleştirir
            // tablo oluşturur
            StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tblName).append("\" (");
            StringBuilder ph = new StringBuilder("VALUES (");
            List<Object> prm = new ArrayList<>();

            if (sch.getForeignKeyColumn() != null && pId != -1) { // foreign key varsa ekler
                sql.append("\"").append(sch.getForeignKeyColumn()).append("\", ");
                ph.append("?, ");
                prm.add(pId);
            }

            for (Map.Entry<String, Object> entry : flat.entrySet()) {
                if (sch.getColumns().containsKey(entry.getKey())) {
                    sql.append("\"").append(entry.getKey()).append("\", ");
                    ph.append("?, ");
                    prm.add(entry.getValue());
                }
            }

            // virgülleri kaldırır
            if (prm.isEmpty()) {
                sql.setLength(sql.length() - 2); // " (" kaldır
                ph.setLength(ph.length() - 8); // "VALUES (" kaldır
                sql.append("DEFAULT VALUES"); // default values ekle
            } else {
                sql.setLength(sql.length() - 2);
                ph.setLength(ph.length() - 2);
                sql.append(") ").append(ph).append(")");
            }

            int genId = dbMgr.executeInsert(sql.toString(), prm);

            // alt tabloları recursive olarak ekle
            for (Map.Entry<String, JsonElement> cEntry : children.entrySet()) {
                String childTbl = tblName + "_" + cEntry.getKey();
                JsonElement childEl = cEntry.getValue();
                
                if (childEl.isJsonArray()) {
                    JsonArray arr = childEl.getAsJsonArray();
                    for (JsonElement item : arr) {
                        if (item.isJsonPrimitive() || item.isJsonNull()) { // primitive veya null ise
                            insertPrimitiveArrayItem(childTbl, sch.getTableName() + "_id", genId, item);
                        } else {
                            insertData(childTbl, item, genId); // obje ise
                        }
                    }
                } else if (childEl.isJsonObject()) {
                    insertData(childTbl, childEl, genId);
                }
            }
        } else if (el.isJsonPrimitive() || el.isJsonNull()) { // array ise
            insertPrimitiveArrayItem(tblName, sch.getForeignKeyColumn(), pId, el);
        }
    }

    private void flattenForInsert(JsonObject o, String pfx, Map<String, Object> flat,
            Map<String, JsonElement> children, int depth) {
        for (Map.Entry<String, JsonElement> entry : o.entrySet()) {
            String k = entry.getKey();
            if (k.equalsIgnoreCase("id")) {
                k = "orijinal_id";
            }
            JsonElement v = entry.getValue();
            String colName = pfx.isEmpty() ? k : pfx + "_" + k;

            if (v.isJsonPrimitive()) {
                JsonPrimitive p = v.getAsJsonPrimitive();
                if (p.isNumber())
                    flat.put(colName, p.getAsNumber());
                else if (p.isBoolean())
                    flat.put(colName, p.getAsBoolean() ? 1 : 0);
                else
                    flat.put(colName, p.getAsString());
            } else if (v.isJsonNull()) {
                flat.put(colName, null);
            } else if (v.isJsonObject()) {
                if (depth >= 1) {
                    children.put(k, v);
                } else {
                    flattenForInsert(v.getAsJsonObject(), colName, flat, children, depth + 1);
                }
            } else if (v.isJsonArray()) {
                // Alt tablo adını düzgün oluşturmak için orijinal anahtarı sakla
                // (tableName_key)
                children.put(k, v);
            }
        }
    }

    private void insertPrimitiveArrayItem(String tblName, String fkCol, int pId, JsonElement el)
            throws SQLException {
        TableSchema sch = schs.get(tblName);

        StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tblName).append("\" (");
        StringBuilder ph = new StringBuilder("VALUES (");
        List<Object> prm = new ArrayList<>();

        if (fkCol != null && pId != -1) {
            sql.append("\"").append(fkCol).append("\", ");
            ph.append("?, ");
            prm.add(pId);
        }

        sql.append("\"value\")");
        ph.append("?)");

        sql.append(" ").append(ph);

        if (el.isJsonNull()) {
            prm.add(null);
        } else {
            JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isNumber())
                prm.add(p.getAsNumber());
            else if (p.isBoolean())
                prm.add(p.getAsBoolean() ? 1 : 0);
            else
                prm.add(p.getAsString());
        }

        dbMgr.executeInsert(sql.toString(), prm);
    }
}
