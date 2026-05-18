package com.sqldonusum.engine;

import java.util.LinkedHashMap;
import java.util.Map;

public class TableSchema {
    private String tableName;
    // Map of columnName -> SQL Data Type (VARCHAR, INTEGER, REAL)
    private Map<String, String> columns;
    private String foreignKeyColumn;

    public TableSchema(String tableName) {
        this.tableName = tableName;
        this.columns = new LinkedHashMap<>();
    }

    public String getTableName() {
        return tableName;
    }

    public Map<String, String> getColumns() {
        return columns;
    }

    public void addColumn(String name, String type) {
        // If column exists, we might need to "upgrade" its type if there is a conflict.
        // For simplicity, we keep the broader type. String > Real > Integer
        if (columns.containsKey(name)) {
            String existingType = columns.get(name);
            if (!existingType.equals(type)) {
                if ("VARCHAR".equals(type) || "VARCHAR".equals(existingType)) {
                    columns.put(name, "VARCHAR");
                } else if ("REAL".equals(type) || "REAL".equals(existingType)) {
                    columns.put(name, "REAL");
                }
            }
        } else {
            columns.put(name, type);
        }
    }

    public String getForeignKeyColumn() {
        return foreignKeyColumn;
    }

    public void setForeignKeyColumn(String foreignKeyColumn) {
        this.foreignKeyColumn = foreignKeyColumn;
    }

    public String generateCreateTableSql() {
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS \"");
        sql.append(tableName).append("\" (\n");
        
        java.util.List<String> defs = new java.util.ArrayList<>();
        defs.add("    id INTEGER PRIMARY KEY AUTOINCREMENT");
        
        if (foreignKeyColumn != null && !foreignKeyColumn.isEmpty()) {
            defs.add("    \"" + foreignKeyColumn + "\" INTEGER");
        }

        for (Map.Entry<String, String> entry : columns.entrySet()) {
            defs.add("    \"" + entry.getKey() + "\" " + entry.getValue());
        }
        
        sql.append(String.join(",\n", defs));
        sql.append("\n);");
        
        String finalSql = sql.toString();
        System.out.println("Generated CREATE TABLE SQL:\n" + finalSql);
        return finalSql;
    }
}
