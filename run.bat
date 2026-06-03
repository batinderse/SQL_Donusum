@echo off
if not exist target\json-sql-converter-1.0-SNAPSHOT.jar (
  echo Jar bulunamadi. Lütfen once `mvn -Pwindows -DskipTests package` calistirin.
  pause
  exit /b 1
)

echo Jar bulundu, calistiriliyor...
java -jar target\json-sql-converter-1.0-SNAPSHOT.jar
pause
