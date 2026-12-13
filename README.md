# Exportador start.gg → Thumbnail Generator

Aplicación de escritorio que toma la URL de un torneo o bracket de start.gg y genera:

- **Lote para thumbnails (.txt):** el archivo de *Thumbnail Generator* (File → Generate
  thumbnails from file), con una línea por set: jugadores, personajes y ronda.
- **Títulos de YouTube (.txt):** junto al lote, `titulos YouTube <nombre>.txt` (no cargarlo en Thumbnail Generator), un título por
  set en el mismo orden: `Torneo: Jugador1 (pj1 / pj2) Vs Jugador2 (pj) | Ronda`
  (todos los personajes usados en el set, los de nombre largo abreviados como DK, ZSS,
  Aegis o C.Falcon para no pasar los 100 caracteres de YouTube, y ronda con nombre completo). También en la pestaña
  **Títulos de YouTube**.
- **Renombrar imágenes:** después de generar en Thumbnail Generator, el botón **Renombrar
  imágenes con títulos** pide el lote y cambia el nombre de cada PNG de `generated_thumbnails`
  por su título (`:` y `|` pasan a `-`, `/` a `,`).
- **Resultados (CSV para Excel):** todas las peleas, incluidas las DQ, con marcador,
  ganador, personajes, juegos, fase y ronda.

## Descargar (sin instalar nada)

1. Descarga **[Exportador-startgg.zip](https://github.com/danielrangelksh/exportador-startgg/raw/main/descargar/Exportador-startgg.zip)**.
2. Descomprímelo y copia `Exportador startgg.jar` y `Abrir Exportador.bat` dentro de la
   carpeta de Thumbnail Generator (donde está `Thumbnail Generator.exe`).
3. Haz doble clic en `Abrir Exportador.bat`. No necesitas Java ni Python: usa el Java que ya
   trae Thumbnail Generator. El archivo `LEEME.txt` del zip explica todo paso a paso,
   incluido cómo conseguir el token de start.gg (botón **¿Cómo lo consigo?** en la ventana).

## Uso

1. Copia `Exportador startgg.jar` y `Abrir Exportador.bat` en la carpeta de
   Thumbnail Generator, y abre el `.bat`. Usa el Java que ya trae la
   app en su carpeta `jre`, así que no hay que instalar nada y Windows no lo bloquea.
   También toma el token de start.gg y los torneos que ya configuraste en la app.
2. Pega la URL del torneo o del bracket y pulsa **Buscar eventos**.
3. Elige el **estilo** (el torneo creado en Thumbnail Generator) y los filtros que quieras.
4. Guarda el lote o los resultados.

El exportador solo usa los estilos (fondos, logos y colores) que ya están configurados en
Thumbnail Generator; no modifica la configuración de la app.

Si no tienes token, pulsa **¿Cómo lo consigo?** en la ventana: abre
https://start.gg/admin/profile/developer, donde se crea con "Create new token".
El token se guarda en `settings/startgg/auth-token.txt`, el mismo archivo que usa la app.

## Formato del lote

    GG;ssbu;Singles SSBU;render
    Braixen;Ansy;jigglypuff;steve;1;1;Grand Final

- Cabecera: `diminutivo;juego;texto fecha/evento;arte`.
- Columnas 5 y 6: alts. start.gg no los informa, así que se usa 1.
- Personajes con el nombre de URL de la app. Si un jugador usó varios, van separados por
  coma. Si no hay dato, va `random`.

## Desarrollo

### Versión Java (la principal)

En `java/`. Solo usa la biblioteca estándar de Java 11 (Swing para la ventana).

    cd java && ./compilar.sh          # o compilar.bat en Windows (requiere JDK 11+)

Sin ventana:

    jre\bin\java.exe -jar "Exportador startgg.jar" --exportar <url-del-evento> GG lote.txt --resultados r.csv

Pruebas: JUnit 5 en `java/src/test`.

### Versión Python (original)

Requiere Python 3.10 o superior. Solo usa la biblioteca estándar.

    python exportador_ventana.pyw                      # ventana
    python -m exportador_startgg <url> -d GG --salida lote.txt --resultados resultados.csv
    python -m pip install pytest && python -m pytest   # pruebas

Para generar el .exe en Windows:

    python -m venv .venv_build
    .venv_build\Scripts\pip install pyinstaller
    .venv_build\Scripts\pyinstaller --onefile --windowed --name "Exportador startgg" exportador_ventana.pyw

## Estructura

- `exportador_startgg/api.py`: consultas a start.gg (paginación, reintentos y límite de solicitudes).
- `exportador_startgg/normalizador.py`: reglas (personajes por ID, DQ, byes y duplicados).
- `exportador_startgg/personajes.py`: nombres de personajes de start.gg → nombres de la app.
- `exportador_startgg/serializador.py` y `resultados.py`: archivos de salida.
- `exportador_startgg/ventana.py`: interfaz.
- `docs/`: especificación de requisitos.
