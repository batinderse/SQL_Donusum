package com.sqldonusum.engine;

import java.util.LinkedHashMap;
import java.util.Map;

public class TableSchema {
    // kolonların adlarını ve veri tiplerini tutar
    private String tblName;
    private Map<String, String> cols;
    private String fkCol;

    public TableSchema(String tblName) {
        this.tblName = tblName;
        this.cols = new LinkedHashMap<>();
    }

    public String getTableName() {
        return tblName;
    }

    public Map<String, String> getColumns() {
        return cols;
    }

    public void addColumn(String name, String type) {
        // kolon var ise veri tipini kontrol eder ve günceller.en genis veri tipi
        // kazanır.
        if (cols.containsKey(name)) {
            String exType = cols.get(name);
            if (!exType.equals(type)) {
                if ("VARCHAR".equals(type) || "VARCHAR".equals(exType)) {
                    cols.put(name, "VARCHAR");
                } else if ("REAL".equals(type) || "REAL".equals(exType)) {
                    cols.put(name, "REAL");
                }
            }
        } else {
            cols.put(name, type);
        }
    }

    public String getForeignKeyColumn() {
        return fkCol;
    }

    public void setForeignKeyColumn(String fkCol) {
        this.fkCol = fkCol;
    }

    public String generateCreateTableSql() {
        // CREATE TABLE sorgusunu olusturur
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS \"");
        sql.append(tblName).append("\" (\n");

        java.util.List<String> defs = new java.util.ArrayList<>();
        defs.add("    id INTEGER PRIMARY KEY AUTOINCREMENT");
        // burası foreign key buraya ekleniyor
        if (fkCol != null && !fkCol.isEmpty()) {
            defs.add("    \"" + fkCol + "\" INTEGER");
        }
        // tablonun kolonlarını ekler
        for (Map.Entry<String, String> entry : cols.entrySet()) {
            defs.add("    \"" + entry.getKey() + "\" " + entry.getValue());
        }
        // sorguyu sonlandırır
        for (int i = 0; i < defs.size(); i++) {
            sql.append(defs.get(i));
            if (i < defs.size() - 1) {
                sql.append(",\n");
            }
        }
        sql.append("\n);"); // parantezi kapatır

        String resSql = sql.toString();
        System.out.println("Generated CREATE TABLE SQL:\n" + resSql);
        return resSql;
    }
}
