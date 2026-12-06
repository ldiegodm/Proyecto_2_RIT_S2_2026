# Resultados del indexador manual

Números y ejemplos para las secciones del índice propio en el documento. El formato completo, byte
por byte, está en el docstring de `indexador/formato.py`. Los datos crudos se anotan en
`estadisticas.csv` de cada carpeta de salida. Para reproducirlos, ver la sección 7.

**Colección.** Para comparar uno a uno con Lucene, las tablas principales usan la misma colección
que `indexador_lucene/RESULTADOS.md`: los **29 406 documentos** de la copia de `arana.db` al 1 de
octubre, que son exactamente los ids del 1 al 29 406 (342 544 083 bytes de texto). La colección final
del proyecto 1 tiene **55 911 documentos** (0,677 GB). Esas corridas están en la sección 5, como
prueba de cómo escala el índice.

## Dónde se midió

| | |
|---|---|
| Computadora | Laptop: Intel Core i5-13420H (8 núcleos: 4 P + 4 E, 12 hilos), 16 GB de RAM, SSD NVMe WD SN740 |
| Sistema | Windows 11 Pro, Python 3.14.0 |
| Configuración | `indexador.conf`: 12 procesos de normalización, codificación vbyte |
| Fecha | 2026-12-05 (colección completa: 2026-12-03) |

(MB = 10⁶ bytes en todo el documento, igual que en los resultados de Lucene.)

## 1. Los 3 índices (29 406 documentos)

| Medida | P1 base | P2 stemming | P3 completo |
|---|---:|---:|---:|
| Documentos | 29 406 | 29 406 | 29 406 |
| Términos (vocabulario) | 628 586 | 574 077 | 625 839 |
| Postings (pares término-documento) | 14 471 645 | 12 296 561 | 12 599 850 |
| Ocurrencias (suma de tf) | 37 207 900 | 34 337 146 | 33 982 931 |
| **Tamaño con vbyte** | **48,4 MB** (48 441 035 B) | **42,0 MB** (41 955 764 B) | **44,3 MB** (44 339 505 B) |
| Tamaño con enteros fijos | 132,2 MB | 113,2 MB | 117,1 MB |
| Bytes por posting (vbyte) | 2,21 | 2,21 | 2,22 |
| Tamaño / texto de la colección | 14,1 % | 12,2 % | 12,9 % |
| **Tiempo total** | **93,1 s** | **69,2 s** | **78,5 s** |
| de eso: normalizar e invertir | 87,9 s | 64,8 s | 72,9 s |
| de eso: idf y normas | 2,3 s | 1,9 s | 2,5 s |
| de eso: escribir el archivo | 2,9 s | 2,5 s | 3,0 s |

Una sola corrida por perfil, así que los tiempos son indicativos. P1 fue la primera, con los `.txt`
todavía fuera de la caché del sistema, lo que probablemente explica que tarde más que P2 y P3.

### Tamaño por sección (P2, vbyte)

| Sección | Qué guarda | Bytes | % |
|---|---|---:|---:|
| Encabezado | magia, conteos y dónde empieza cada sección | 96 | 0,0 % |
| Documentos | `id_bd`, términos y norma: 12 B × 29 406 | 352 872 | 0,8 % |
| Vocabulario | desplazamiento de la cadena, df, idf y desplazamiento de la lista: 16 B × 574 077 | 9 185 232 | 21,9 % |
| Cadenas | 1 byte de largo + el término | 5 298 251 | 12,6 % |
| Postings | pares (gap, tf) en byte variable | 27 119 313 | 64,6 % |

Lectura de las tablas:

- **El tamaño lo deciden las listas de postings** (dos tercios del archivo). Por eso la decisión
  que más pesa es cómo se codifican.
- **La codificación de byte variable deja el índice en 37 % del tamaño con enteros fijos.** Una
  lista guarda la distancia al documento anterior (el gap), no el número de documento. En un término
  frecuente los gaps son pequeños, y un gap menor que 128 ocupa un solo byte; casi todos los tf
  también caben en uno. En promedio cada par (documento, tf) ocupa 2,2 bytes, contra 8 con dos
  enteros de 4 bytes (Manning et al., 2008, sec. 5.3.1).
- **P2 da el índice más pequeño**: Porter2 junta variantes (`fossil`/`fossils`), lo que baja 8,7 %
  los términos y 15 % los postings respecto a P1. P3 tiene casi tantos términos como P1, porque las
  fechas, las edades geológicas (`66ma`) y los binomiales agregan términos nuevos, casi todos raros.
- **Casi todo el tiempo (unos 94 %) se va en normalizar.** Calcular los pesos y escribir el
  archivo toma unos 5 s. Por eso la normalización corre en paralelo, un proceso por núcleo, y
  la inversión se hace en el proceso principal, recibiendo los documentos en orden. Así el
  resultado no depende de la cantidad de procesos: con 1 y con 3 sale el mismo archivo, byte por
  byte (lo comprueba una prueba).
- **Qué se guarda y qué no.** Se guarda tf, idf y la norma de cada documento: con eso se calcula el
  coseno sin volver a leer la colección. No se guardan posiciones, porque TF-IDF no las usa: no
  habría búsqueda por frase, pero el índice sería mucho más grande. En Lucene, guardar
  posiciones lo triplica.

## 2. Equivalencia con Lucene

Requisito: *Lucene debe implementar las mismas estrategias de normalización que la implementación propia.*

**Totales.** Con los mismos 29 406 documentos, los totales del índice propio son idénticos a los
del índice de Lucene (`indexador_lucene/RESULTADOS.md`, sección 1) en los tres perfiles:

| Perfil | Términos | Postings | Ocurrencias | ¿Igual a Lucene? |
|---|---:|---:|---:|---|
| P1 base | 628 586 | 14 471 645 | 37 207 900 | sí |
| P2 stemming | 574 077 | 12 296 561 | 34 337 146 | sí |
| P3 completo | 625 839 | 12 599 850 | 33 982 931 | sí |

**Término por término.** El subcomando `vocabulario` lee el `.idx` ya escrito y exporta cada
término con su df y su cf (la suma de los tf de su lista), en el formato
`termino<TAB>df<TAB>cf` que usa `indexador_lucene/herramientas/comparar_vocabularios.py`. Ese
archivo se comparó con el vocabulario de referencia que calcula `vocabulario_paleonorm.py`
directamente sobre los `.txt`. Es la misma referencia contra la que Diego comparó Lucene.

| Perfil | Términos | Solo en el índice propio | Solo en la referencia | df o cf distintos | Resultado |
|---|---:|---:|---:|---:|---|
| P1 base | 628 586 | 0 | 0 | 0 | **idénticos** |
| P2 stemming | 574 077 | 0 | 0 | 0 | **idénticos** |
| P3 completo | 625 839 | 0 | 0 | 0 | **idénticos** |

Como los dos índices coinciden con la misma referencia, tienen el mismo contenido. La única diferencia
es la herramienta. Esta comparación también prueba que el archivo binario se escribe y se lee bien:
el vocabulario sale del `.idx`, no de la memoria del indexador.

## 3. Comparación con Lucene (29 406 documentos)

| | P1 | P2 | P3 |
|---|---:|---:|---:|
| Índice propio (vbyte) | 48,4 MB | 42,0 MB | 44,3 MB |
| Lucene | 30,6 MB | 26,4 MB | 27,6 MB |
| Propio / Lucene | ×1,58 | ×1,59 | ×1,61 |
| Tiempo propio (12 procesos, i5-13420H) | 93,1 s | 69,2 s | 78,5 s |
| Tiempo Lucene (20 hilos, i9-13900H) | 15,9 s | 17,9 s | 32,9 s |

Dónde está la diferencia de tamaño (P2):

| Parte | Propio | Lucene | Por qué |
|---|---:|---:|---|
| Listas de postings | 27,1 MB (2,21 B/posting) | 20,0 MB `.doc` (1,63 B/posting) | Lucene empaca los gaps en bloques de 128 con la cantidad justa de **bits** de cada bloque (*frame of reference*, Lemire y Boytsov, 2015). El byte variable redondea cada número a bytes enteros |
| Diccionario | 14,5 MB (vocabulario + cadenas) | 4,9 MB (`.tim` + `.tip`) | Lucene guarda una sola vez los prefijos comunes de términos vecinos y usa un FST como índice. El propio guarda registros fijos de 16 bytes, incluido el idf, que se podría calcular a partir de df |
| Documentos | 0,35 MB (id, largo y norma) | 1,4 MB (`.fdt`: id, url y título) + 0,03 MB de normas | El propio no guarda url ni título: los toma de `arana.db` al consultar |

Mejoras posibles que quedaron fuera, por simplicidad del código y para que el archivo se pueda leer
con `hexdump -C`:
- codificación por bloques y *front coding* del diccionario (Manning et al., 2008, sec. 5.2.2), que
  bajaría el diccionario a menos de la mitad;
- quitar el idf del vocabulario (ahorra 4 B por término, 2,3 MB en P2);
- códigos γ o empaque por bits en las listas (sec. 5.3.2).

Sobre el tiempo: las máquinas son distintas, así que la comparación es solo indicativa. En las dos,
el costo está en la normalización, no en construir el índice: en el propio, el 94 % del tiempo; en
Lucene, analizar y agregar se lleva entre el 51 % y el 83 %. `PaleoAnalyzer` (Java, con hilos)
normaliza varias veces más rápido que `paleonorm` (Python, con procesos).

## 4. Cómo se ve el archivo con `hexdump -C` (P2, 29 406 documentos)

El archivo es big-endian, así que los números se leen tal cual: `00 00 72 de` es 0x72de = 29 406.
Los comandos para ver cada parte son:

```bash
hexdump -C -n 96 p2_stemming_vbyte.idx                 # encabezado
hexdump -C -s 0x60 -n 36 p2_stemming_vbyte.idx         # 3 primeros documentos
hexdump -C -s 0x80fad8 -n 16 p2_stemming_vbyte.idx     # registro de "stegosaurus"
hexdump -C -s 0xd89513 -n 12 p2_stemming_vbyte.idx     # su cadena
hexdump -C -s 0x24a30d5 -n 16 p2_stemming_vbyte.idx    # el inicio de su lista
```

`python -m indexador resumen ARCHIVO` imprime dónde empieza cada sección. `python -m indexador
termino ARCHIVO stegosaurus` imprime dónde está el registro y la lista de ese término.

### Encabezado

```
00000000  50 41 4c 45 4f 49 44 58  00 01 01 00 00 00 72 de  |PALEOIDX......r.|
00000010  00 08 c2 7d 00 00 00 00  00 00 00 00 00 bb a1 71  |...}...........q|
00000020  00 00 00 00 00 00 00 60  00 00 00 00 00 05 62 c8  |.......`......b.|
00000030  00 00 00 00 00 91 8a 98  00 00 00 00 00 e2 62 e3  |..............b.|
00000040  00 00 00 00 02 80 31 b4  70 32 5f 73 74 65 6d 6d  |......1.p2_stemm|
00000050  69 6e 67 00 00 00 00 00  00 00 00 00 00 00 00 00  |ing.............|
```

| Bytes | Campo | Valor |
|---|---|---|
| `50 41 4c 45 4f 49 44 58` | magia | `PALEOIDX` |
| `00 01` | versión | 1 |
| `01` | codificación | 1 = vbyte |
| `00` | relleno | |
| `00 00 72 de` | N (documentos) | 29 406 |
| `00 08 c2 7d` | V (términos) | 574 077 |
| `00 00 00 00` | relleno | |
| `00 00 00 00 00 bb a1 71` | P (postings) | 12 296 561 |
| `… 00 00 00 60` | off_docs | 96 |
| `… 00 05 62 c8` | off_vocab | 352 968 |
| `… 00 91 8a 98` | off_cadenas | 9 538 200 |
| `… 00 e2 62 e3` | off_postings | 14 836 451 |
| `… 02 80 31 b4` | tam_total | 41 955 764 (el tamaño del archivo) |
| `70 32 5f 73 …` | perfil | `p2_stemming` |

### Documentos (12 bytes cada uno)

```
00000060  00 00 00 01 00 00 01 fb  42 ca 83 99 00 00 00 02  |........B.......|
00000070  00 00 00 d5 42 99 9d af  00 00 00 03 00 00 03 d4  |....B...........|
00000080  43 2e 24 9f                                       |C.$.|
```

Documento 0: `id_bd` = 1, 0x1fb = 507 términos y norma `42 ca 83 99` = 101,26 (float32). Documento 1:
`id_bd` = 2, 213 términos. Documento 2: `id_bd` = 3, 980 términos.

### El término "stegosaurus": registro, cadena y lista

Es el registro 506 241 del vocabulario, en off_vocab + 506 241 × 16 = 0x80fad8:

```
0080fad8  00 47 0a 7b 00 00 02 52  40 b4 24 e5 01 67 cd f2  |.G.{...R@.$..g..|
```

| Bytes | Campo | Valor |
|---|---|---|
| `00 47 0a 7b` | off_cadena | 0x470a7b → la cadena está en 0x918a98 + 0x470a7b = **0xd89513** |
| `00 00 02 52` | df | 594 documentos |
| `40 b4 24 e5` | idf | 5,6295 = log2(29 406 / 594) |
| `01 67 cd f2` | off_lista | 0x167cdf2 → la lista está en 0xe262e3 + 0x167cdf2 = **0x24a30d5** |

La cadena: un byte de largo (0x0b = 11) y el texto.

```
00d89513  0b 73 74 65 67 6f 73 61  75 72 75 73              |.stegosaurus|
```

El inicio de la lista. Cada número en byte variable termina en el byte que tiene el bit alto en 1
(≥ 0x80), y su valor es ese byte menos 0x80. Los números se alternan: gap, tf, gap, tf…

```
024a30d5  84 81 81 81 86 81 83 81  84 81 84 82 87 81 8b 82  |................|
```

| Bytes | gap | Documento | tf | `id_bd` |
|---|---:|---:|---:|---:|
| `84 81` | 4 | 4 | 1 | 5 |
| `81 81` | 1 | 5 | 1 | 6 |
| `86 81` | 6 | 11 | 1 | 12 |
| `83 81` | 3 | 14 | 1 | 15 |
| `84 81` | 4 | 18 | 1 | 19 |
| `84 82` | 4 | 22 | **2** | 23 |
| `87 81` | 7 | 29 | 1 | 30 |
| `8b 82` | 11 | 40 | 2 | 41 |

Cada par ocupa 2 bytes, contra 8 con enteros fijos. La lista completa de los 594 documentos ocupa
1 256 bytes (2,1 por par). Un gap o un tf mayor que 127 ocupa dos bytes o más. Por ejemplo, 824 se
escribe `06 b8` (el ejemplo de Manning et al., 2008, tabla 5.4, que es una de las pruebas).

### Una consulta

```
$ python -m indexador buscar p2_stemming_vbyte.idx "When did Stegosaurus live? 150 million years ago" -k 5
Consulta normalizada (p2_stemming): stegosaurus live 150 million year ago

 1. 0.3852  [5999] Stegosaurus strikes out | Natural History Museum
 2. 0.3563  [96] Stegosaurus time-lapse | Natural History Museum
 3. 0.3266  [60] Studying the Stegosaurus skeleton | Natural History Museum
 4. 0.3260  [89] Putting the skin on Stegosaurus | Natural History Museum
 5. 0.2942  [4724] Stegosaurus | Natural History Museum
```

La consulta se normaliza con el mismo perfil del índice, que está escrito en el encabezado. El
ranking es el coseno con pesos w = (1 + log2 f) · idf, en el documento y en la consulta. Solo se
leen las listas de los términos de la consulta y las normas, nunca los `.txt`. Cada consulta tarda
unos 15 a 20 ms.

## 5. Cómo escala: la colección completa (55 911 documentos)

| Medida | P1 | P2 | P3 |
|---|---:|---:|---:|
| Términos | 977 122 | 900 932 | 980 897 |
| Postings | 26 680 013 | 22 690 158 | 23 309 611 |
| Ocurrencias | 73 436 885 | 68 115 284 | 67 541 919 |
| Tamaño con vbyte | 85,2 MB | 74,0 MB | 78,1 MB |
| Tamaño con enteros fijos | 239,2 MB | 205,0 MB | 212,3 MB |
| Tiempo (vbyte) | 169,5 s | 126,1 s | 138,7 s |

Con 1,9 veces más documentos (1,98 veces más ocurrencias), en P2:
- las **listas de postings crecen 1,85 veces**, casi en proporción a la colección;
- el **vocabulario crece solo 1,57 veces**. Es la ley de Heaps: V = k·T^β, con β = ln 1,57 /
  ln 1,98 ≈ 0,66 (Manning et al., 2008, sec. 5.1.1, reportan β ≈ 0,49 para Reuters; aquí es más
  alto porque la colección mezcla sitios y PDF, con muchos nombres, números y errores de extracción);
- el **índice crece 1,76 veces** y el tiempo 1,82 veces, es decir, de forma lineal.

## 6. Pruebas

`cd indexador_manual && python -m pytest`: 13 pruebas, todas pasan. Cubren:
- el byte variable con los ejemplos de Manning (824 → `06 b8`) y la ida y vuelta de las listas;
- el encabezado, las secciones y las cadenas byte por byte sobre una colección pequeña
  calculable a mano;
- df, idf, normas, el coseno y el vocabulario con df y cf;
- que la codificación fija y vbyte den el mismo índice;
- que 1 y 3 procesos den el mismo archivo;
- el perfil con stemming y `estadisticas.csv`.

## 7. Cómo reproducir

```bash
cd indexador_manual
python -m indexador construir                                       # colección completa, según indexador.conf
python -m indexador construir --perfil ../normalizacion/perfiles/p1_base.conf --limite 29406 --salida ../indices/manual_29406
python -m indexador construir --codificacion fija                   # la versión con enteros fijos
python -m indexador resumen ../indices/manual_29406/p2_stemming_vbyte.idx
python -m indexador vocabulario ../indices/manual_29406/p2_stemming_vbyte.idx p2_manual.tsv
python ../indexador_lucene/herramientas/vocabulario_paleonorm.py --conf ../normalizacion/perfiles/p2_stemming.conf \
    --datos ../datos --max-docs 29406 --salida p2_paleonorm.tsv
python ../indexador_lucene/herramientas/comparar_vocabularios.py p2_manual.tsv p2_paleonorm.tsv
```

## Fuentes

- Manning, C. D., Raghavan, P. y Schütze, H. (2008). *Introduction to Information Retrieval*.
  Cambridge University Press. Sec. 5.1.1 (ley de Heaps), 5.2.1 (diccionario como cadena),
  5.2.2 (bloques y *front coding*), 5.3.1 (byte variable) y 5.3.2 (códigos γ); sec. 6.2–6.3 (TF-IDF y
  coseno).
- Lemire, D. y Boytsov, L. (2015). Decoding billions of integers per second through vectorization.
  *Software: Practice and Experience*, 45(1), 1–29. Sobre la codificación por bloques de bits que
  usa Lucene.
