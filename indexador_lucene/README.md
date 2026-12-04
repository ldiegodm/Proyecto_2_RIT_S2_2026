# Indexador de PaleoBusca con Apache Lucene 9.12.1

Construye los mismos 3 índices que el indexador propio (perfiles `p1_base`, `p2_stemming` y
`p3_completo`), pero con Apache Lucene. La normalización **no se reimplementa**: se usa
`PaleoAnalyzer` de `../normalizacion/java`, que lee los mismos `.conf` y recursos que `paleonorm`
(Python). Así la única diferencia entre los dos índices es la herramienta.

Es un programa aparte del arañador y se puede correr en cualquier momento: solo lee `arana.db`
(en modo solo lectura) y los `.txt` del repositorio.

| Archivo | Qué es |
|---|---|
| `indexador.conf` | Configuración (formato INI de Linux, `clave = valor`) |
| `src/main/java/paleobusca/lucene/IndexadorLucene.java` | Programa `indexar-lucene` |
| `src/main/java/paleobusca/lucene/EstadisticasLucene.java` | Programa `estadisticas-lucene`: tamaños, conteos, palabras de muestra, volcado del vocabulario |
| `src/main/java/paleobusca/lucene/Coleccion.java` | Lectura de `arana.db` + `.txt` |
| `src/test/.../IndiceGoldenTest.java` | Los casos de `normalizacion/pruebas/golden.tsv` pasando por `IndexWriter` |
| `herramientas/vocabulario_paleonorm.py` | Vocabulario de referencia calculado con `paleonorm` (Python) |
| `herramientas/comparar_vocabularios.py` | Compara dos vocabularios `termino<TAB>df<TAB>cf` |
| `medir.sh` | Mediciones para el documento (3 repeticiones + variantes) |
| `LUCENE_INTERNO.md` | **Cómo guarda Lucene el índice** (segmentos, archivos, compresión, fórmula de pesos) |
| `RESULTADOS.md` | **Mediciones y comparación** (para el documento) |

## Requisitos

- Java 21 (Gradle 8.6 se descarga solo con `./gradlew`).
- Los datos del proyecto 1 en `../datos` (`arana.db` y `repositorio/`). Esa carpeta no va en git.
  Se puede copiar, o enlazar sin copiar:
  - Windows (PowerShell): `New-Item -ItemType Junction -Path ..\datos -Target "RUTA\Arañador Py\datos"`
  - Linux: `ln -s "RUTA/Arañador Py/datos" ../datos`
  - o pasar `--datos RUTA` al programa.

Se usa Gradle (no Maven) porque la normalización ya era un proyecto Gradle: `settings.gradle` la
incluye como *composite build* y compila el mismo código, sin copiarlo.

## Uso

```bash
cd indexador_lucene
./gradlew test installDist          # compila y corre las pruebas (normalizacion/java se compila sola)

# Los 3 índices -> ../indices/lucene/<perfil>/ y una fila por índice en ../indices/lucene/mediciones.csv
build/install/indexar-lucene/bin/indexar-lucene --conf indexador.conf

# Solo un perfil, otra carpeta de datos, prueba corta
build/install/indexar-lucene/bin/indexar-lucene --perfil ../normalizacion/perfiles/p2_stemming.conf \
    --datos D:/datos --max-docs 1000

# Cambiar cualquier opción del .conf sin editarlo
build/install/indexar-lucene/bin/indexar-lucene --set indexador.ocurrencias=posiciones --salida ../indices/con_posiciones

# Estadísticas de un índice (informe en Markdown) y volcado del vocabulario
build/install/indexar-lucene/bin/estadisticas-lucene --indice ../indices/lucene/p2_stemming \
    --perfil ../normalizacion/perfiles/p2_stemming.conf --conf indexador.conf \
    --top 25 --informe resultados/estadisticas_p2_stemming.md --vocabulario p2_lucene.tsv
```

En Windows los programas son `indexar-lucene.bat` y `estadisticas-lucene.bat` (o se corren desde
Git Bash como arriba).

## Comparar con el índice propio

El acuerdo pide que la cantidad de términos y los documentos por término coincidan. Para comprobarlo
término por término sobre **toda** la colección:

```bash
# 1. vocabulario de Lucene
build/install/indexar-lucene/bin/estadisticas-lucene --indice ../indices/lucene/p2_stemming --vocabulario p2_lucene.tsv
# 2. vocabulario del índice propio, en el mismo formato: termino<TAB>df<TAB>cf, ordenado por bytes UTF-8.
#    Mientras el lector del índice propio no lo exporte, se puede usar la referencia de paleonorm:
python herramientas/vocabulario_paleonorm.py --conf ../normalizacion/perfiles/p2_stemming.conf \
    --datos ../datos --salida p2_python.tsv
# 3. comparar
python herramientas/comparar_vocabularios.py p2_lucene.tsv p2_python.tsv
```

Resultado actual: **idénticos en los 3 perfiles** (ver RESULTADOS.md).

## Configuración (`indexador.conf`)

| Sección | Clave | Valores | Por defecto |
|---|---|---|---|
| `[coleccion]` | `datos` | carpeta con `arana.db` y `repositorio/` | `../datos` |
| | `base_datos` | archivo SQLite dentro de `datos` | `arana.db` |
| | `max_docs` | 0 = todos | 0 |
| `[indexador]` | `perfiles` | `.conf` de normalización separados por coma | los 3 |
| | `salida` | carpeta; se crea `<salida>/<perfil>/` | `../indices/lucene` |
| | `hilos` | 0 = uno por núcleo | 0 |
| | `ram_buffer_mb` | MB antes de escribir un segmento | 256 |
| | `ocurrencias` | `frecuencias` (doc + tf) o `posiciones` | `frecuencias` |
| | `fusionar_segmentos` | `si`/`no` (`forceMerge(1)` al final) | `si` |
| | `archivo_compuesto` | `si`/`no` (`.cfs`) | `no` |
| | `compresion_almacenados` | `compresion` (DEFLATE) o `velocidad` (LZ4) | `compresion` |
| | `similitud` | `clasica` (TF-IDF) o `bm25` | `clasica` |
| `[medicion]` | `equipo` | texto que se anota en `mediciones.csv` | |
| | `muestra` | palabras para comparar, separadas por coma | |

Igual que en los perfiles: comentarios con `#` o `;` en su propia línea y rutas relativas a la
carpeta del `.conf`.
