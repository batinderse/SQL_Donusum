# SQL_Donusum — JSON to SQLite Dönüştürücü

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=flat&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/UI-JavaFX%2017-4285F4?style=flat)
![SQLite](https://img.shields.io/badge/Database-SQLite-003B57?style=flat&logo=sqlite&logoColor=white)
![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=flat&logo=apachemaven&logoColor=white)

Karmaşık ve iç içe (nested) JSON verilerini otomatik şema çıkarımıyla ilişkisel SQLite tablolarına dönüştüren JavaFX masaüstü uygulaması.

## Öne Çıkan Özellikler

- **Otomatik Şema Keşfi (`JsonToSqlConverter`, `TableSchema`):** JSON nesnelerini ve dizilerini analiz ederek uygun SQL sütun tiplerini ve tablo şemalarını dinamik olarak üretir.
- **İlişkisel Tablo ve Foreign Key Desteği:** İç içe geçmiş JSON dizileri için alt tablolar ve yabancı anahtar (`foreignKey`) ilişkileri kurar.
- **Yerel SQLite Entegrasyonu (`DatabaseManager`):** Oluşturulan `CREATE TABLE` ve `INSERT` sorgularını SQLite JDBC üzerinden doğrudan `dynamic_data.db` veritabanına işler.
- **JavaFX Arayüzü (`MainController`, `main.fxml`):** JSON yükleme, dönüşüm çalıştırma ve sonuçları inceleme için masaüstü arayüzü.
- **Hazır Test Senaryoları:** Depoda `sample.json`, `complex_sample.json`, `test_basit.json`, `test_orta.json` ve `test_zor.json` örnek dosyaları bulunur.

## Gereksinimler

- JDK 17
- Apache Maven
- JavaFX destekli masaüstü ortamı

## Çalıştırma

Proje kök dizininde Maven ile bağımlılıkları indirip uygulamayı başlatın:

```bash
mvn clean javafx:run
```
