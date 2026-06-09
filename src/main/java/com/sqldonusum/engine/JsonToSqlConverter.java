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

        discoverSchema(rootTbl, rootEl, null);

        for (TableSchema sch : schs.values()) {
            dbMgr.executeSql(sch.generateCreateTableSql());
        }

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
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(autoC);
        }
    }

    private void discoverSchema(String tblName, JsonElement el, String fk) {
        TableSchema sch = schs.get(tblName);
        if (sch == null) {
            sch = new TableSchema(tblName);
            if (fk != null) {
                sch.setForeignKeyColumn(fk);
            }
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
            String cleanKey = k.replace(" ", "_").trim().toLowerCase();
            if (cleanKey.equals("id")) {
                cleanKey = "orijinal_id";
            }
            JsonElement v = entry.getValue();
            String colName = pfx.isEmpty() ? cleanKey : pfx + "_" + cleanKey;

            if (v.isJsonPrimitive() || v.isJsonNull()) {
                sch.addColumn(colName, determineSqlType(v));
            } else if (v.isJsonObject()) {
                if (depth >= 1) { // 3nf için gerekli eger object derinliği 1den fazlaysa child tablo oluşturulur
                    String childTbl = sch.getTableName() + "_" + cleanKey;
                    discoverSchema(childTbl, v, sch.getTableName() + "_id");
                } else { // depth 0 ise aynı tabloya ekle
                    discoverObjectSchema(sch, v.getAsJsonObject(), colName, depth + 1);
                }
            } else if (v.isJsonArray()) { // 1nf için gerekli eger dizi arrayse child tablo oluşturulur
                String childTbl = sch.getTableName() + "_" + cleanKey;
                discoverSchema(childTbl, v, sch.getTableName() + "_id");
            }
        }
    }

    private String determineSqlType(JsonElement el) {
        if (el.isJsonNull()) {
            return "VARCHAR";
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
            return "INTEGER";
        }
        return "VARCHAR";
    }

    private void insertData(String tblName, JsonElement el, int pId) throws SQLException {
        TableSchema sch = schs.get(tblName);

        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            Map<String, Object> flat = new HashMap<>();
            Map<String, JsonElement> children = new HashMap<>();

            flattenForInsert(o, "", flat, children, 0);
            StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tblName).append("\" (");
            StringBuilder ph = new StringBuilder("VALUES (");
            List<Object> prm = new ArrayList<>();

            if (sch.getForeignKeyColumn() != null && pId != -1) {
                sql.append("\"").append(sch.getForeignKeyColumn()).append("\", ");
                ph.append("?, ");
                prm.add(pId);
            }

            for (Map.Entry<String, Object> entry : flat.entrySet()) {
                String cleanKey = entry.getKey();
                if (!sch.getColumns().containsKey(cleanKey)) {
                    continue;
                }
                sql.append("\"").append(cleanKey).append("\", ");
                ph.append("?, ");
                prm.add(entry.getValue());
            }

            if (prm.isEmpty()) {
                sql.setLength(sql.length() - 2);
                ph.setLength(ph.length() - 8);
                sql.append("DEFAULT VALUES");
            } else {
                sql.setLength(sql.length() - 2);
                ph.setLength(ph.length() - 2);
                sql.append(") ").append(ph).append(")");
            }

            int genId = dbMgr.executeInsert(sql.toString(), prm);

            for (Map.Entry<String, JsonElement> cEntry : children.entrySet()) {
                String childTbl = tblName + "_" + cEntry.getKey();
                JsonElement childEl = cEntry.getValue();

                if (childEl.isJsonArray()) {
                    JsonArray arr = childEl.getAsJsonArray();
                    for (JsonElement item : arr) {
                        if (item.isJsonPrimitive() || item.isJsonNull()) {
                            insertPrimitiveArrayItem(childTbl, sch.getTableName() + "_id", genId, item);
                        } else {
                            insertData(childTbl, item, genId);
                        }
                    }
                } else if (childEl.isJsonObject()) {
                    insertData(childTbl, childEl, genId);
                }
            }
        } else if (el.isJsonPrimitive() || el.isJsonNull()) {
            insertPrimitiveArrayItem(tblName, sch.getForeignKeyColumn(), pId, el);
        }
    }

    private void flattenForInsert(JsonObject o, String pfx, Map<String, Object> flat,
            Map<String, JsonElement> children, int depth) {
        for (Map.Entry<String, JsonElement> entry : o.entrySet()) {
            String k = entry.getKey();
            String cleanKey = k.replace(" ", "_").trim().toLowerCase();
            if (cleanKey.equals("id")) {
                cleanKey = "orijinal_id";
            }
            JsonElement v = entry.getValue();
            String colName = pfx.isEmpty() ? cleanKey : pfx + "_" + cleanKey;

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
                    children.put(cleanKey, v);
                } else {
                    flattenForInsert(v.getAsJsonObject(), colName, flat, children, depth + 1);
                }
            } else if (v.isJsonArray()) {
                children.put(cleanKey, v);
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
