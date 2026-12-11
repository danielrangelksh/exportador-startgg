#!/bin/sh
# Compila para Java 11 (el que trae Thumbnail Generator) y arma el .jar.
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac --release 11 -encoding UTF-8 -d out src/main/java/exportador/*.java
printf 'Main-Class: exportador.Ventana\n' > out/manifest.txt
jar cfm "Exportador startgg.jar" out/manifest.txt -C out exportador
echo "Listo: Exportador startgg.jar"
