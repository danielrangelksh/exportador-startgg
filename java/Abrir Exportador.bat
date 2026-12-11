@echo off
rem Abre el Exportador start.gg con el Java que ya trae Thumbnail Generator.
cd /d "%~dp0"
if not exist "%~dp0jre\bin\javaw.exe" (
  echo.
  echo  No encuentro la carpeta "jre" de Thumbnail Generator.
  echo.
  echo  Copia "Exportador startgg.jar" y "Abrir Exportador.bat" dentro de la
  echo  carpeta de Thumbnail Generator ^(donde esta "Thumbnail Generator.exe"^)
  echo  y vuelve a abrir "Abrir Exportador.bat" desde ahi.
  echo.
  pause
  exit /b 1
)
start "" "%~dp0jre\bin\javaw.exe" -jar "%~dp0Exportador startgg.jar"
