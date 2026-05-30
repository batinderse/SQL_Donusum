package com.sqldonusum.engine;

import java.util.LinkedHashMap;
import java.util.Map;

public class TableSchema {
    // kolonların adlarını ve veri tiplerini tutar
    private String tableName;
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
        // kolon var ise veri tipini kontrol eder ve günceller.en genis veri tipi
        // kazanır.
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
        // CREATE TABLE sorgusunu olusturur
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS \"");
        sql.append(tableName).append("\" (\n");

        java.util.List<String> defs = new java.util.ArrayList<>();
        defs.add("    id INTEGER PRIMARY KEY AUTOINCREMENT");
        // burası foreign key buraya ekleniyor
        if (foreignKeyColumn != null && !foreignKeyColumn.isEmpty()) {
            defs.add("    \"" + foreignKeyColumn + "\" INTEGER");
        }
        // tablonun kolonlarını ekler
        for (Map.Entry<String, String> entry : columns.entrySet()) {
            defs.add("    \"" + entry.getKey() + "\" " + entry.getValue());
        }
        // sorguyu sonlandırır
        sql.append(String.join(",\n", defs)); // virgülleri ekler aralarına
        sql.append("\n);"); // parantezi kapatır

        String finalSql = sql.toString();
        System.out.println("Generated CREATE TABLE SQL:\n" + finalSql);
        return finalSql;
    }
}
