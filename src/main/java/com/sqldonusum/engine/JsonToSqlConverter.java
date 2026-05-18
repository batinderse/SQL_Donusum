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
        
        // 1. Discover Schema
        discoverSchema(rootTableName, rootElement, null);

        // 2. Create Tables
        for (TableSchema schema : schemas.values()) {
            dbManager.executeSql(schema.generateCreateTableSql());
        }

        // 3. Insert Data
        if (rootElement.isJsonArray()) {
            JsonArray array = rootElement.getAsJsonArray();
            for (JsonElement element : array) {
                insertData(rootTableName, element, -1);
            }
        } else if (rootElement.isJsonObject()) {
            insertData(rootTableName, rootElement, -1);
        }
    }

    private void discoverSchema(String tableName, JsonElement element, String foreignKey) {
        TableSchema schema = schemas.computeIfAbsent(tableName, k -> {
            TableSchema newSchema = new TableSchema(k);
            if (foreignKey != null) {
                newSchema.setForeignKeyColumn(foreignKey);
            }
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
            if (key.equalsIgnoreCase("id")) {
                key = "orijinal_id";
            }
            JsonElement val = entry.getValue();
            String columnName = prefix.isEmpty() ? key : prefix + "_" + key;

            if (val.isJsonPrimitive() || val.isJsonNull()) {
                schema.addColumn(columnName, determineSqlType(val));
            } else if (val.isJsonObject()) {
                // Flatten nested objects
                discoverObjectSchema(schema, val.getAsJsonObject(), columnName);
            } else if (val.isJsonArray()) {
                // Create child table for array
                String childTableName = schema.getTableName() + "_" + key;
                discoverSchema(childTableName, val, schema.getTableName() + "_id");
            }
        }
    }

    private String determineSqlType(JsonElement element) {
        if (element.isJsonNull()) {
            return "VARCHAR"; // Default fallback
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
            return "INTEGER"; // SQLite doesn't have a separate BOOLEAN class
        }
        return "VARCHAR";
    }

    private void insertData(String tableName, JsonElement element, int parentId) throws SQLException {
        TableSchema schema = schemas.get(tableName);
        
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            Map<String, Object> flatData = new HashMap<>();
            Map<String, JsonArray> childArrays = new HashMap<>();
            
            flattenForInsert(obj, "", flatData, childArrays);

            StringBuilder sql = new StringBuilder("INSERT INTO \"").append(tableName).append("\" (");
            StringBuilder placeholders = new StringBuilder("VALUES (");
            List<Object> params = new ArrayList<>();

            if (schema.getForeignKeyColumn() != null && parentId != -1) {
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

            // Remove trailing commas
            if (params.isEmpty()) {
                // If it's empty, we might just be inserting an empty row to get an ID
                sql.setLength(sql.length() - 2); // Remove " ("
                placeholders.setLength(placeholders.length() - 8); // Remove "VALUES ("
                sql.append("DEFAULT VALUES");
            } else {
                sql.setLength(sql.length() - 2);
                placeholders.setLength(placeholders.length() - 2);
                sql.append(") ").append(placeholders).append(")");
            }

            int generatedId = dbManager.executeInsert(sql.toString(), params);

            // Handle child arrays
            for (Map.Entry<String, JsonArray> childEntry : childArrays.entrySet()) {
                String childTableName = tableName + "_" + childEntry.getKey();
                JsonArray array = childEntry.getValue();
                for (JsonElement item : array) {
                    if (item.isJsonPrimitive() || item.isJsonNull()) {
                        // Array of primitives e.g. ["a", "b"]
                        insertPrimitiveArrayItem(childTableName, schema.getTableName() + "_id", generatedId, item);
                    } else {
                        insertData(childTableName, item, generatedId);
                    }
                }
            }
        } else if (element.isJsonPrimitive() || element.isJsonNull()) {
            // For root arrays of primitives, though rare.
            insertPrimitiveArrayItem(tableName, schema.getForeignKeyColumn(), parentId, element);
        }
    }

    private void flattenForInsert(JsonObject obj, String prefix, Map<String, Object> flatData, Map<String, JsonArray> childArrays) {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            String key = entry.getKey();
            if (key.equalsIgnoreCase("id")) {
                key = "orijinal_id";
            }
            JsonElement val = entry.getValue();
            String columnName = prefix.isEmpty() ? key : prefix + "_" + key;

            if (val.isJsonPrimitive()) {
                JsonPrimitive p = val.getAsJsonPrimitive();
                if (p.isNumber()) flatData.put(columnName, p.getAsNumber());
                else if (p.isBoolean()) flatData.put(columnName, p.getAsBoolean() ? 1 : 0);
                else flatData.put(columnName, p.getAsString());
            } else if (val.isJsonNull()) {
                flatData.put(columnName, null);
            } else if (val.isJsonObject()) {
                flattenForInsert(val.getAsJsonObject(), columnName, flatData, childArrays);
            } else if (val.isJsonArray()) {
                // We keep the original key to form the child table name properly (tableName_key)
                childArrays.put(key, val.getAsJsonArray());
            }
        }
    }

    private void insertPrimitiveArrayItem(String tableName, String fkColumn, int parentId, JsonElement element) throws SQLException {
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
            if (p.isNumber()) params.add(p.getAsNumber());
            else if (p.isBoolean()) params.add(p.getAsBoolean() ? 1 : 0);
            else params.add(p.getAsString());
        }

        dbManager.executeInsert(sql.toString(), params);
    }
}
