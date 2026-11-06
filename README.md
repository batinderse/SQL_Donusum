# SQL_Donusum

JSON verilerini SQL dönüşüm iş akışında kullanmaya yönelik Java masaüstü uygulaması. Proje Maven ile derlenir; arayüz JavaFX, JSON işlemleri Gson ve yerel veritabanı SQLite JDBC ile desteklenir.

## Gereksinimler

- JDK 17
- Maven
- JavaFX için desteklenen bir masaüstü ortamı

## Çalıştırma

Proje kök dizininde:

```bash
mvn clean javafx:run
```

Depoda hızlı başlangıç ve daha karmaşık senaryoları denemek için `sample.json`, `complex_sample.json` ve `test_*.json` örnekleri bulunur. Uygulama bağımlılıklarını Maven `pom.xml` dosyasından indirir.
