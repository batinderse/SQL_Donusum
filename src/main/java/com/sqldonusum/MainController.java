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

    @FXML
    private TextArea queryInputArea;

    @FXML
    private TableView<List<Object>> queryResultTable;

    @FXML
    private Label queryErrorLabel;

    private DatabaseManager dbManager = new DatabaseManager();

    @FXML
    public void initialize() {
        dbManager.setSqlListener(sql -> {
            javafx.application.Platform.runLater(() -> {
                if (sqlLogArea != null) {
                    sqlLogArea.appendText(sql + "\n");
                }
            });
        });
    }

    @FXML
    public void handleLoadJson() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select JSON File");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON Files", "*.json"));
        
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
            alert.setTitle("Database Reset");
            alert.setHeaderText(null);
            alert.setContentText("All tables have been successfully dropped.");
            alert.showAndWait();
        } catch (Exception e) {
            showError("Database Error", e.getMessage());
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
                queryErrorLabel.setText("Query executed successfully.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
            } else {
                int affected = dbManager.executeUpdate(sql);
                queryErrorLabel.setText(affected + " rows affected.");
                queryErrorLabel.setStyle("-fx-text-fill: green;");
            }
        } catch (Exception e) {
            queryErrorLabel.setText("Error: " + e.getMessage());
            queryErrorLabel.setStyle("-fx-text-fill: red;");
        }
    }

    private void processJsonFile(File file) {
        try (FileReader reader = new FileReader(file)) {
            // Drop all previous tables to prevent data accumulation or schema mismatch
            dbManager.resetDatabase();
            
            JsonElement rootElement = JsonParser.parseReader(reader);
            
            // 1. Display in TreeView
            TreeItem<String> rootItem = new TreeItem<>(file.getName());
            populateTreeView(rootItem, rootElement);
            jsonTreeView.setRoot(rootItem);
            
            // Extract base table name from filename
            String baseTableName = file.getName().replace(".json", "").replaceAll("[^a-zA-Z0-9_]", "");
            if (baseTableName.isEmpty() || Character.isDigit(baseTableName.charAt(0))) {
                baseTableName = "table_" + baseTableName;
            }

            // 2. Convert and Insert into DB
            JsonToSqlConverter converter = new JsonToSqlConverter();
            converter.processAndInsert(baseTableName, rootElement);
            
            // 3. Render TableViews
            renderDatabaseTables();

        } catch (Exception e) {
            showError("Processing Error", e.getMessage());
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
            showError("Rendering Error", "Could not load tables from DB: " + e.getMessage());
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
