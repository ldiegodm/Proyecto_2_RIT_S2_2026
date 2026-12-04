# Resultados del indexador de Lucene

Números para las secciones de estadísticas y de comparación del documento. Los datos crudos están en
`resultados/` (`mediciones_oficial.csv`, `mediciones_variantes.csv` y un informe por índice
`estadisticas_<perfil>.md` con el tamaño de cada archivo, los 25 términos más frecuentes y las
palabras de muestra). Se reproducen con `./medir.sh` y `estadisticas-lucene` (ver README.md).

## Dónde se midió

| | |
|---|---|
| Computadora | Laptop: Intel Core i9-13900H (14 núcleos: 6 P + 8 E, 20 hilos), 16 GB de RAM, SSD NVMe Samsung MZVL21T0 |
| Sistema | Windows 11 Home 10.0.26200, Java 21.0.5 (HotSpot), Apache Lucene 9.12.1 |
| Configuración | `indexador.conf`: 20 hilos, 256 MB de búfer, `DOCS_AND_FREQS`, `forceMerge(1)`, DEFLATE para campos almacenados, `ClassicSimilarity` |
| Fecha | 2026-11-26 |

**Colección** (proyecto 1, `arana.db`): 29 406 documentos, 342 544 083 bytes de texto (326,7 MB),
49,3 millones de palabras. Los 29 406 `.txt` existen (ninguno faltante).

## 1. Los 3 índices

Tiempos: **mediana de 6 corridas** (mínimo–máximo entre paréntesis). La variación es grande porque
es una laptop (turbo y temperatura), así que conviene citar la mediana. Los conteos son exactos e
iguales en todas las corridas; el tamaño varía menos de 0,1 % entre corridas (ver nota 3).

| Medida | P1 base | P2 stemming | P3 completo |
|---|---:|---:|---:|
| Documentos | 29 406 | 29 406 | 29 406 |
| Términos (vocabulario) | 628 586 | 574 077 | 625 839 |
| Postings (pares término-documento) | 14 471 645 | 12 296 561 | 12 599 850 |
| Ocurrencias (suma de tf) | 37 207 900 | 34 337 146 | 33 982 931 |
| Términos que aparecen en un solo documento | 355 157 (56,5 %) | 334 516 (58,3 %) | 360 395 (57,6 %) |
| **Tamaño en disco** | **30,6 MB** (30 620 666 B) | **26,4 MB** (26 377 382 B) | **27,6 MB** (27 598 375 B) |
| Tamaño / texto de la colección | 8,9 % | 7,7 % | 8,1 % |
| **Tiempo total de indexación** | **15,9 s** (12,3–20,9) | **17,9 s** (14,4–23,0) | **32,9 s** (23,8–45,2) |
| de eso: analizar y agregar | 8,1 s | 12,8 s | 27,2 s |
| de eso: `forceMerge(1)` | 2,6 s | 1,5 s | 1,5 s |
| Velocidad | 1 850 docs/s · 21,5 MB/s | 1 640 docs/s · 19,1 MB/s | 890 docs/s · 10,4 MB/s |

(MB = 10⁶ bytes en todo el documento, salvo donde se indica.)

Lectura de la tabla:

- **P2 da el índice más pequeño**: Porter2 junta variantes (`fossil`/`fossils`, `dinosaur`/`dinosaurs`),
  lo que baja 8,7 % los términos y 15 % los postings respecto a P1, y el índice 14 %.
- **P3 tiene casi tantos términos como P1** (−0,4 %), pero 13 % menos postings: la lematización
  junta las formas frecuentes, mientras que las fechas (`20261119`), las edades (`66ma`) y los
  binomiales (`tyrannosaurus_rex`) agregan términos nuevos, casi todos raros.
- **P3 es el más lento** (casi el doble que P2): el preprocesamiento aplica muchas expresiones
  regulares más (fechas, tiempo geológico, 48 expresiones de varias palabras). El costo está en
  la normalización, no en Lucene.
- En los tres, la mayoría de los términos aparece en un solo documento (ley de Zipf).

### Tamaño por archivo

| Archivo | Qué guarda | P1 | P2 | P3 |
|---|---|---:|---:|---:|
| `.doc` | listas de postings (doc + tf) | 23,66 MB (77,3 %) | 20,00 MB (75,8 %) | 20,68 MB (74,9 %) |
| `.tim` | diccionario de términos | 5,37 MB (17,5 %) | 4,80 MB (18,2 %) | 5,32 MB (19,3 %) |
| `.fdt` | campos almacenados (id, url, título) | 1,40 MB (4,6 %) | 1,40 MB (5,3 %) | 1,41 MB (5,1 %) |
| `.tip` | índice del diccionario (FST) | 0,16 MB (0,5 %) | 0,15 MB (0,6 %) | 0,16 MB (0,6 %) |
| `.nvd` | normas (1 byte por documento) | 29 465 B | 29 465 B | 29 465 B |
| resto | metadatos (`.si .fnm .fdx .fdm .tmd .psm .nvm segments_N`) | < 2 KB | < 2 KB | < 2 KB |

La explicación de cada archivo está en LUCENE_INTERNO.md.

### Palabras de muestra (documentos que contienen el término · ocurrencias totales)

| Palabra | P1 base | P2 stemming | P3 completo |
|---|---|---|---|
| dinosaur | `dinosaur` 9 519 · 61 272 | `dinosaur` 11 943 · 115 296 | `dinosaur` 11 986 · 117 632 |
| dinosaurs | `dinosaurs` 8 859 · 53 877 | `dinosaur` (igual) | `dinosaur` (igual) |
| fossils | `fossils` 14 752 · 74 708 | `fossil` 20 443 · 206 123 | `fossil` 20 183 · 191 419 |
| T. rex | `rex` 3 563 · 13 032 | `rex` 3 572 · 13 087 | `tyrannosaurus_rex` 3 361 · 11 722 |
| palaeontology | `palaeontology` 4 498 · 14 832 | `palaeontolog` 5 024 · 17 008 | `paleontology` 10 141 · 44 923 |
| paleontology | `paleontology` 7 631 · 30 089 | `paleontolog` 8 841 · 38 617 | `paleontology` (igual) |
| teeth | `teeth` 6 568 · 35 655 | `teeth` 6 569 · 35 658 | `tooth` 7 446 · 56 273 |
| found | `found` 15 022 · 63 479 | `found` 15 226 · 64 231 | `find` 17 700 · 85 466 |
| 66 million years ago | `66`, `million`, `years`, `ago` | `66`, `million`, `year`, `ago` | `66ma` 1 910 · 3 827 |
| Triceratops | `triceratops` 911 · 3 147 | `triceratops` 911 · 3 148 | `triceratops` 894 · 2 979 |

Se ven las políticas en acción: solo el tesauro de P3 une `palaeontology` y `paleontology` (el
stemmer no lo logra); solo los lemas de P3 unen `teeth`→`tooth` y `found`→`find`; los géneros
protegidos no se cortan en P2 (`triceratops`, no `triceratop`). Las tablas completas, con todas las
palabras de `[medicion] muestra`, están en `resultados/estadisticas_<perfil>.md`.

## 2. Equivalencia con el índice propio

Requisito: *Lucene debe implementar las mismas estrategias de normalización que la implementación propia.*

1. **Casos compartidos** (`normalizacion/pruebas/golden.tsv`, 20 casos × 3 perfiles):
   - `GoldenTest` (analizador solo): 62 de 62 pruebas pasan.
   - `IndiceGoldenTest` (cada caso pasa por `IndexWriter` con la configuración del indexador y se
     lee lo que quedó en el índice, término y frecuencia): 60 de 60 pasan, más una prueba de punta a
     punta con una base SQLite pequeña.
2. **Colección completa**: se exportó el vocabulario de cada índice de Lucene (`término, df, cf`) y se
   comparó con el que produce `paleonorm` (la normalización de Python del índice propio) sobre los
   mismos 29 406 documentos:

| Perfil | Términos | Postings | Ocurrencias | Solo en Lucene | Solo en Python | df o cf distintos | Resultado |
|---|---:|---:|---:|---:|---:|---:|---|
| P1 base | 628 586 | 14 471 645 | 37 207 900 | 0 | 0 | 0 | **idénticos** |
| P2 stemming | 574 077 | 12 296 561 | 34 337 146 | 0 | 0 | 0 | **idénticos** |
| P3 completo | 625 839 | 12 599 850 | 33 982 931 | 0 | 0 | 0 | **idénticos** |

Cuando el índice propio esté listo, su lector debe exportar el mismo formato
(`término<TAB>df<TAB>cf`, ordenado por bytes UTF-8) y `herramientas/comparar_vocabularios.py` lo
compara con el de Lucene. Si los números coinciden con esta tabla, los dos índices tienen el mismo
contenido y la única diferencia es la herramienta.

## 3. Qué cambia con cada decisión (variantes)

Cada variante cambia **una sola** opción de `indexador.conf`. Es una corrida por variante, así que
los tiempos son solo indicativos (ver la variación de la sección 1); los tamaños sí son estables.

| Variante | Opción | P1 | P2 | P3 | Efecto |
|---|---|---:|---:|---:|---|
| **Oficial** | — | 30,6 MB | 26,4 MB | 27,6 MB | |
| Con posiciones | `ocurrencias = posiciones` | 92,6 MB | 83,0 MB | 84,0 MB | **×3,0 a ×3,2**: se agrega `.pos` (una posición por ocurrencia) |
| Sin fusionar | `fusionar_segmentos = no` | 36,6 MB (11 seg.) | 31,1 MB | 33,1 MB | **+18 a 20 %**: 11 diccionarios repiten los términos comunes; se ahorran 1,5–2,6 s |
| LZ4 | `compresion_almacenados = velocidad` | 31,4 MB | 27,1 MB | 28,3 MB | **+2,5 %**: `.fdt` pasa de 1,4 a 2,2 MB |
| Archivo compuesto | `archivo_compuesto = si` | 30,6 MB | 26,4 MB | 27,6 MB | igual: solo empaqueta los archivos en `.cfs` |
| BM25 | `similitud = bm25` | 30,6 MB | 26,4 MB | 27,6 MB | igual: la función de pesos no cambia el índice (nota 2) |
| Un hilo | `hilos = 1` | 29,7 MB · 55 s | 25,5 MB · 98 s | 26,7 MB · 192 s | 20 hilos son **3,5 a 5,8 veces** más rápidos; un hilo da un índice 3 % más pequeño (nota 3) |

Conclusiones para la defensa:

- **Lo que más pesa en el tamaño es guardar posiciones**: lo triplica. Como TF-IDF solo
  necesita tf, no se guardan (no habría búsqueda por frase).
- **Fusionar en un segmento** cuesta 1,5–2,6 s y ahorra ~19 %. Vale la pena porque el profesor
  prioriza el tamaño y el índice no se actualiza en línea.
- **La paralelización es lo que más baja el tiempo.** No escala ×20 porque los núcleos E del
  procesador son más lentos y porque el `commit` (escribir los segmentos) y la fusión son en serie.

**Nota 1.** Con 20 hilos, P1 es el más rápido (menos reglas). Con un hilo, P3 tarda 3,5 veces lo de
P1: casi todo el tiempo es normalización.

**Nota 2.** Se comprobó con un solo hilo (orden determinista) que el índice con `bm25` y el índice con
`clasica` tienen todos sus archivos del mismo tamaño, y que solo difieren unos 20 bytes por archivo:
el identificador aleatorio del segmento en el encabezado y la suma de verificación del pie. La norma
(longitud del documento) la calcula `Similarity.computeNorm` igual para las dos; los pesos se
calculan al consultar.

**Nota 3.** Con varios hilos, los documentos entran al índice en un orden distinto en cada corrida,
y eso cambia el tamaño en menos de 0,1 %. Con un hilo entran en orden de `id`, es decir, agrupados
por sitio y por fecha de descarga: las diferencias entre ids son más pequeñas (`.doc`: 19,4 MB contra
20,0 MB) y las URL vecinas se parecen, así que se comprimen mejor (`.fdt`: 1,16 MB contra 1,40 MB).
Es el efecto de reordenar documentos para comprimir mejor las listas invertidas (Silvestri, 2007).

## Fuentes

- Silvestri, F. (2007). Sorting out the document identifier assignment problem. *ECIR 2007*, LNCS 4425, 101–112.
- Las de LUCENE_INTERNO.md.
