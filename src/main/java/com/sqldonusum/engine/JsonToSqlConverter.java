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

    private DatabaseManager dbManager;
    private Map<String, TableSchema> schemas;

    public JsonToSqlConverter() {
        this.dbManager = new DatabaseManager();
        this.schemas = new HashMap<>();
    }

    public void processAndInsert(String rootTableName, JsonElement rootElement) throws SQLException {
        schemas.clear();

        // şemayı keşfet
        discoverSchema(rootTableName, rootElement, null);

        // tabloları oluştur
        for (TableSchema schema : schemas.values()) {
            dbManager.executeSql(schema.generateCreateTableSql());
        }

        // Verileri ekle
        java.sql.Connection conn = dbManager.connect();
        boolean autoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            if (rootElement.isJsonArray()) {
                JsonArray array = rootElement.getAsJsonArray();
                for (JsonElement element : array) {
                    insertData(rootTableName, element, -1);
                }
            } else if (rootElement.isJsonObject()) {
                insertData(rootTableName, rootElement, -1);
            }
            conn.commit(); // işlemleri kaydeder
        } catch (SQLException e) {
            conn.rollback(); // hata olursa geri alır
            throw e;
        } finally {
            conn.setAutoCommit(autoCommit); // işlemleri geri alır
        }
    }

    private void discoverSchema(String tableName, JsonElement element, String foreignKey) {
        TableSchema schema = schemas.computeIfAbsent(tableName, k -> {
            TableSchema newSchema = new TableSchema(k);
            if (foreignKey != null) {
                newSchema.setForeignKeyColumn(foreignKey); // foreign key sütunu belirler
            } // JSON'u gezerek hangi tablolar ve kolonlar gerektiğini bulur. Array görünce
              // kendi kendini tekrar çağırır (recursive).
            return newSchema;
        });

        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            discoverObjectSchema(schema, obj, "");
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (JsonElement item : array) {
                discoverSchema(tableName, item, foreignKey);
            }
        } else if (element.isJsonPrimitive() || element.isJsonNull()) {
            schema.addColumn("value", determineSqlType(element));
        }
    }

    private void discoverObjectSchema(TableSchema schema, JsonObject obj, String prefix) {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            String key = entry.getKey();
            if (key.equalsIgnoreCase("id")) { // id kolonunu orijinal_id olarak değiştirir
                key = "orijinal_id";
            }
            JsonElement val = entry.getValue();
            String columnName = prefix.isEmpty() ? key : prefix + "_" + key;

            if (val.isJsonPrimitive() || val.isJsonNull()) { // eğer ilkel veri ise
                schema.addColumn(columnName, determineSqlType(val));
            } else if (val.isJsonObject()) { // yoksa obje ise
                // iç içe objeleri düzleştirir
                discoverObjectSchema(schema, val.getAsJsonObject(), columnName);
            } else if (val.isJsonArray()) { // yoksa array ise
                // alt tablo oluşturur
                String childTableName = schema.getTableName() + "_" + key;
                discoverSchema(childTableName, val, schema.getTableName() + "_id");
            }
        }
    }

    private String determineSqlType(JsonElement element) {
        if (element.isJsonNull()) {
            return "VARCHAR"; // veritabanında veri yoksa VARCHAR olarak ayarlar
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            String numStr = primitive.getAsString();
            if (numStr.contains(".")) {
                return "REAL";
            } else {
                return "INTEGER";
            }
        } else if (primitive.isBoolean()) {
            return "INTEGER"; // sqlite boolean desteklemediği için int olarak ayarlar
        }
        return "VARCHAR"; // sayı veya boolean değilse string olarak ayarlar
    }

    private void insertData(String tableName, JsonElement element, int parentId) throws SQLException {
        TableSchema schema = schemas.get(tableName); // tablo şeması

        if (element.isJsonObject()) { // eğer obje ise
            JsonObject obj = element.getAsJsonObject();
            Map<String, Object> flatData = new HashMap<>();
            Map<String, JsonArray> childArrays = new HashMap<>();

            flattenForInsert(obj, "", flatData, childArrays); // verileri düzleştirir
            // tablo oluşturur
            StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tableName).append("\" (");
            StringBuilder placeholders = new StringBuilder("VALUES (");
            List<Object> params = new ArrayList<>();

            if (schema.getForeignKeyColumn() != null && parentId != -1) { // foreign key varsa ekler
                sql.append("\"").append(schema.getForeignKeyColumn()).append("\", ");
                placeholders.append("?, ");
                params.add(parentId);
            }

            for (Map.Entry<String, Object> entry : flatData.entrySet()) {
                if (schema.getColumns().containsKey(entry.getKey())) {
                    sql.append("\"").append(entry.getKey()).append("\", ");
                    placeholders.append("?, ");
                    params.add(entry.getValue());
                }
            }

            // virgülleri kaldırır
            if (params.isEmpty()) {
                sql.setLength(sql.length() - 2); // " (" kaldır
                placeholders.setLength(placeholders.length() - 8); // "VALUES (" kaldır
                sql.append("DEFAULT VALUES"); // default values ekle
            } else {
                sql.setLength(sql.length() - 2);
                placeholders.setLength(placeholders.length() - 2);
                sql.append(") ").append(placeholders).append(")");
            }

            int generatedId = dbManager.executeInsert(sql.toString(), params);

            // alt tabloları recursive olarak ekle
            for (Map.Entry<String, JsonArray> childEntry : childArrays.entrySet()) {
                String childTableName = tableName + "_" + childEntry.getKey();
                JsonArray array = childEntry.getValue();
                for (JsonElement item : array) {
                    if (item.isJsonPrimitive() || item.isJsonNull()) { // primitive veya null ise
                        insertPrimitiveArrayItem(childTableName, schema.getTableName() + "_id", generatedId, item);
                    } else {
                        insertData(childTableName, item, generatedId); // obje ise
                    }
                }
            }
        } else if (element.isJsonPrimitive() || element.isJsonNull()) { // array ise
            insertPrimitiveArrayItem(tableName, schema.getForeignKeyColumn(), parentId, element);
        }
    }

    private void flattenForInsert(JsonObject obj, String prefix, Map<String, Object> flatData,
            Map<String, JsonArray> childArrays) {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            String key = entry.getKey();
            if (key.equalsIgnoreCase("id")) {
                key = "orijinal_id";
            }
            JsonElement val = entry.getValue();
            String columnName = prefix.isEmpty() ? key : prefix + "_" + key;

            if (val.isJsonPrimitive()) {
                JsonPrimitive p = val.getAsJsonPrimitive();
                if (p.isNumber())
                    flatData.put(columnName, p.getAsNumber());
                else if (p.isBoolean())
                    flatData.put(columnName, p.getAsBoolean() ? 1 : 0);
                else
                    flatData.put(columnName, p.getAsString());
            } else if (val.isJsonNull()) {
                flatData.put(columnName, null);
            } else if (val.isJsonObject()) {
                flattenForInsert(val.getAsJsonObject(), columnName, flatData, childArrays);
            } else if (val.isJsonArray()) {
                // Alt tablo adını düzgün oluşturmak için orijinal anahtarı sakla
                // (tableName_key)
                childArrays.put(key, val.getAsJsonArray());
            }
        }
    }

    private void insertPrimitiveArrayItem(String tableName, String fkColumn, int parentId, JsonElement element)
            throws SQLException {
        TableSchema schema = schemas.get(tableName);

        StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tableName).append("\" (");
        StringBuilder placeholders = new StringBuilder("VALUES (");
        List<Object> params = new ArrayList<>();

        if (fkColumn != null && parentId != -1) {
            sql.append("\"").append(fkColumn).append("\", ");
            placeholders.append("?, ");
            params.add(parentId);
        }

        sql.append("\"value\")");
        placeholders.append("?)");

        sql.append(" ").append(placeholders);

        if (element.isJsonNull()) {
            params.add(null);
        } else {
            JsonPrimitive p = element.getAsJsonPrimitive();
            if (p.isNumber())
                params.add(p.getAsNumber());
            else if (p.isBoolean())
                params.add(p.getAsBoolean() ? 1 : 0);
            else
                params.add(p.getAsString());
        }

        dbManager.executeInsert(sql.toString(), params);
    }
}
