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

    @FXML
    private TextArea sqlLogArea;
    // arayuze baglanma
    @FXML
    private TextArea queryInputArea;

    @FXML
    private TableView<List<Object>> queryResultTable;

    @FXML
    private Label queryErrorLabel;

    private DatabaseManager dbManager = new DatabaseManager();

    @FXML
    public void initialize() { // DatabaseManager'a listener bağlar
        dbManager.setSqlListener(sql -> {
            javafx.application.Platform.runLater(() -> {
                if (sqlLogArea != null) {
                    sqlLogArea.appendText(sql + "\n");
                }
            });
        }); // SQL query'lerini dinler ve SQL log alanına yazar.
    }

    @FXML
    public void handleLoadJson() { // JSON dosyasını yükler
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("JSON dosyası yükle");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON dosyaları", "*.json"));

        Stage stage = (Stage) jsonTreeView.getScene().getWindow();
        File file = fileChooser.showOpenDialog(stage);

        if (file != null) {
            processJsonFile(file);
        }
    }

    @FXML
    public void handleResetDb() {
        try {
            dbManager.resetDatabase();
            tablesTabPane.getTabs().clear();
            jsonTreeView.setRoot(null);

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
            String upperSql = sql.trim().toUpperCase();
            if (upperSql.startsWith("SELECT")) {
                DatabaseManager.TableData data = dbManager.executeQuery(sql);
                // Sütun başlıklarını oluştur VE Tabloview ekle

                for (int i = 0; i < data.columns.size(); i++) {
                    final int colIndex = i;
                    TableColumn<List<Object>, String> column = new TableColumn<>(data.columns.get(i));
                    column.setCellValueFactory(cellData -> {
                        Object val = cellData.getValue().get(colIndex);
                        return new SimpleStringProperty(val == null ? "NULL" : val.toString());
                    });
                    queryResultTable.getColumns().add(column);
                }

                queryResultTable.getItems().addAll(data.rows);
                queryErrorLabel.setText("Sorgu başarıyla çalıştı.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
            } else {
                int affected = dbManager.executeUpdate(sql);
                queryErrorLabel.setText(affected + " satır etkilendi.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
            }
        } catch (Exception e) {
            queryErrorLabel.setText("Hata: " + e.getMessage());
            queryErrorLabel.setStyle("-fx-text-fill: red;");
        }
    }

    private void processJsonFile(File file) {
        try (FileReader reader = new FileReader(file)) {
            // once temızler
            dbManager.resetDatabase();

            JsonElement rootElement = JsonParser.parseReader(reader);

            // TreeView için kök öğeyi oluştur
            TreeItem<String> rootItem = new TreeItem<>(file.getName());
            populateTreeView(rootItem, rootElement);
            jsonTreeView.setRoot(rootItem);

            // Dosya adından tablo adını çıkar
            String baseTableName = file.getName().replace(".json", "").replaceAll("[^a-zA-Z0-9_]", "");
            if (baseTableName.isEmpty() || Character.isDigit(baseTableName.charAt(0))) {
                baseTableName = "table_" + baseTableName;
            }

            // DB'ye dönüştür ve ekle
            JsonToSqlConverter converter = new JsonToSqlConverter();
            converter.processAndInsert(baseTableName, rootElement);

            // Tabloları oluştur ve tabloview'lara ekle
            renderDatabaseTables();

        } catch (Exception e) {
            showError("İşlem hatası", e.getMessage());
            e.printStackTrace();
        }
    }

    private void populateTreeView(TreeItem<String> parentItem, JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                TreeItem<String> item = new TreeItem<>(entry.getKey());
                parentItem.getChildren().add(item);
                populateTreeView(item, entry.getValue());
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                TreeItem<String> item = new TreeItem<>("[" + i + "]");
                parentItem.getChildren().add(item);
                populateTreeView(item, array.get(i));
            }
        } else if (element.isJsonPrimitive()) {
            parentItem.setValue(parentItem.getValue() + " : " + element.getAsString());
        } else if (element.isJsonNull()) {
            parentItem.setValue(parentItem.getValue() + " : null");
        }
    }

    private void renderDatabaseTables() {
        tablesTabPane.getTabs().clear();
        try {
            List<String> tables = dbManager.getAllTables();
            for (String tableName : tables) {
                DatabaseManager.TableData data = dbManager.getTableData(tableName);

                TableView<List<Object>> tableView = new TableView<>();
                tableView.setPlaceholder(new Label("Tabloda sütun bulunamadı"));

                for (int i = 0; i < data.columns.size(); i++) {
                    final int colIndex = i;
                    TableColumn<List<Object>, String> column = new TableColumn<>(data.columns.get(i));
                    column.setCellValueFactory(cellData -> {
                        Object val = cellData.getValue().get(colIndex);
                        return new SimpleStringProperty(val == null ? "NULL" : val.toString());
                    });
                    tableView.getColumns().add(column);
                }

                tableView.getItems().addAll(data.rows);

                Tab tab = new Tab(tableName);
                tab.setContent(tableView);
                tablesTabPane.getTabs().add(tab);
            }
        } catch (Exception e) {
            showError("Görüntüleme hatası", "Tablolar veritabanından yüklenemedi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
