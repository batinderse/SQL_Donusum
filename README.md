# JSON → SQL Converter (JavaFX)

Gereksinimler
- Java 17 veya üstü
- Maven (PATH içine eklenmiş olmalı)

Derleme (Windows için örnek):

```powershell
mvn -Pwindows -DskipTests package
```

Oluşan JAR:
- `target/json-sq l-converter-1.0-SNAPSHOT.jar` (veya `target/json-sql-converter-1.0-SNAPSHOT.jar`)

Çalıştırma:

```powershell
java -jar target/json-sql-converter-1.0-SNAPSHOT.jar
```

Notlar
- Maven yüklü değilse `mvn` komutu bulunamaz. IDE (IntelliJ/VSCode) üzerinden paketlemeyi de çalıştırabilirsiniz.
- İsterseniz `jpackage` ile Windows installer oluşturabilirim.
