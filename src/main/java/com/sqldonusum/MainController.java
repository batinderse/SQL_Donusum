package com.sqldonusum;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sqldonusum.database.DatabaseManager;
import com.sqldonusum.engine.JsonToSqlConverter;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.FileReader;
import java.util.List;
import java.util.Map;

public class MainController {

    @FXML
    private TreeView<String> jsonTreeView;

    @FXML
    private TabPane tablesTabPane;

    // arayuze baglanma
    @FXML
    private TextArea queryInputArea;

    @FXML
    private Label loadedFileLabel;

    @FXML
    private TableView<List<Object>> queryResultTable;

    @FXML
    private Label queryErrorLabel;

    private DatabaseManager dbMgr = new DatabaseManager();

    @FXML
    public void initialize() { 
        // Log alanı kaldırıldı, SQL dinleme kapatıldı
    }

    @FXML
    public void handleLoadJson() { // JSON dosyasını yükler
        FileChooser fc = new FileChooser();
        fc.setTitle("JSON dosyası yükle");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON dosyaları", "*.json"));

        Stage stg = (Stage) jsonTreeView.getScene().getWindow();
        File f = fc.showOpenDialog(stg);

        if (f != null) {
            processJsonFile(f);
        }
    }

    @FXML
    public void handleResetDb() {
        try {
            dbMgr.resetDatabase();
            tablesTabPane.getTabs().clear();
            jsonTreeView.setRoot(null);
            
            if (loadedFileLabel != null) {
                loadedFileLabel.setText("Henüz bir dosya yüklenmedi.");
                loadedFileLabel.setStyle("-fx-text-fill: gray; -fx-padding: 5 0 0 10;");
            }

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Veritabanı tamamen sıfırlandı");
            alert.setHeaderText(null);
            alert.setContentText("Tüm tablolar başarıyla silindi.");
            alert.showAndWait();
        } catch (Exception e) {
            showError("Veritabanı hatası", e.getMessage());
        }
    }

    @FXML
    public void handleRunQuery() {
        String sql = queryInputArea.getText();
        if (sql == null || sql.trim().isEmpty()) {
            return;
        }

        queryErrorLabel.setText("");
        queryErrorLabel.setStyle("");
        queryResultTable.getColumns().clear();
        queryResultTable.getItems().clear();

        try {
            String uSql = sql.trim().toUpperCase();
            if (uSql.startsWith("SELECT")) {
                DatabaseManager.TableData data = dbMgr.executeQuery(sql);
                // Sütun başlıklarını oluştur VE Tabloview ekle

                for (int i = 0; i < data.columns.size(); i++) {
                    final int colIdx = i;
                    TableColumn<List<Object>, String> col = new TableColumn<>(data.columns.get(i));
                    col.setCellValueFactory(cell -> {
                        Object val = cell.getValue().get(colIdx);
                        return new SimpleStringProperty(val == null ? "NULL" : val.toString());
                    });
                    queryResultTable.getColumns().add(col);
                }

                queryResultTable.getItems().addAll(data.rows);
                queryErrorLabel.setText("Sorgu başarıyla çalıştı.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
                renderDatabaseTables();
            } else {
                int aff = dbMgr.executeUpdate(sql);
                queryErrorLabel.setText(aff + " satır eklendi.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
                renderDatabaseTables();
            }
        } catch (Exception e) {
            queryErrorLabel.setText("Hata: " + e.getMessage());
            queryErrorLabel.setStyle("-fx-text-fill: red;");
        }
    }

    private void processJsonFile(File f) {
        try (FileReader fr = new FileReader(f)) {
            // once temızler
            dbMgr.resetDatabase();

            JsonElement rootEl = JsonParser.parseReader(fr);

            // TreeView için kök öğeyi oluştur
            TreeItem<String> rootItem = new TreeItem<>(f.getName());
            populateTreeView(rootItem, rootEl);
            jsonTreeView.setRoot(rootItem);

            // Dosya adından tablo adını çıkar
            String baseTbl = f.getName().replace(".json", "").replaceAll("[^a-zA-Z0-9_]", "");
            if (baseTbl.isEmpty() || Character.isDigit(baseTbl.charAt(0))) {
                baseTbl = "table_" + baseTbl;
            }

            // DB'ye dönüştür ve ekle
            JsonToSqlConverter conv = new JsonToSqlConverter();
            conv.processAndInsert(baseTbl, rootEl);

            // Tabloları oluştur ve tabloview'lara ekle
            renderDatabaseTables();
            
            if (loadedFileLabel != null) {
                loadedFileLabel.setText("Yüklenen dosya: " + f.getName());
                loadedFileLabel.setStyle("-fx-text-fill: green; -fx-font-weight: bold; -fx-padding: 5 0 0 10;");
            }

        } catch (Exception e) {
            showError("İşlem hatası", e.getMessage());
            e.printStackTrace();
        }
    }

    private void populateTreeView(TreeItem<String> pItem, JsonElement el) {
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : o.entrySet()) {
                TreeItem<String> item = new TreeItem<>(entry.getKey());
                pItem.getChildren().add(item);
                populateTreeView(item, entry.getValue());
            }
        } else if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (int i = 0; i < arr.size(); i++) {
                TreeItem<String> item = new TreeItem<>("[" + i + "]");
                pItem.getChildren().add(item);
                populateTreeView(item, arr.get(i));
            }
        } else if (el.isJsonPrimitive()) {
            pItem.setValue(pItem.getValue() + " : " + el.getAsString());
        } else if (el.isJsonNull()) {
            pItem.setValue(pItem.getValue() + " : null");
        }
    }

    private void renderDatabaseTables() {
        tablesTabPane.getTabs().clear();
        try {
            List<String> tbls = dbMgr.getAllTables();
            for (String tblName : tbls) {
                DatabaseManager.TableData data = dbMgr.getTableData(tblName);

                TableView<List<Object>> tv = new TableView<>();
                tv.setPlaceholder(new Label("Tabloda sütun bulunamadı"));

                for (int i = 0; i < data.columns.size(); i++) {
                    final int colIdx = i;
                    TableColumn<List<Object>, String> col = new TableColumn<>(data.columns.get(i));
                    col.setCellValueFactory(cell -> {
                        Object val = cell.getValue().get(colIdx);
                        return new SimpleStringProperty(val == null ? "NULL" : val.toString());
                    });
                    tv.getColumns().add(col);
                }

                tv.getItems().addAll(data.rows);

                Tab tab = new Tab(tblName);
                tab.setContent(tv);
                tablesTabPane.getTabs().add(tab);
            }
        } catch (Exception e) {
            showError("Görüntüleme hatası", "Tablolar veritabanından yüklenemedi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void showError(String title, String msg) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        alert.showAndWait();
    }
}
