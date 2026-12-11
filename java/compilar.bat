@echo off
rem Compila para Java 11 (el que trae Thumbnail Generator) y arma el .jar. Requiere un JDK 11 o superior.
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac --release 11 -encoding UTF-8 -d out src\main\java\exportador\*.java || exit /b 1
echo Main-Class: exportador.Ventana> out\manifest.txt
jar cfm "Exportador startgg.jar" out\manifest.txt -C out exportador
echo Listo: Exportador startgg.jar
