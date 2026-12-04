# Cómo guarda Lucene 9.12.1 el índice de PaleoBusca

Material para las secciones "estructura interna" y "comparación" del documento. Todo lo de aquí se
comprobó de dos formas: con la documentación oficial de Lucene 9.12 (javadoc del paquete
`codecs.lucene912` y de las clases citadas) y con los propios índices que generó el indexador
(`estadisticas-lucene`, constantes del jar de Lucene 9.12.1 leídas con `javap`).

## 1. Qué es un índice de Lucene

Lucene no escribe un solo archivo: escribe **segmentos**. Cada segmento es un índice invertido
completo e independiente, que se puede consultar por separado (javadoc `lucene912`, *Segments*).

1. `IndexWriter` acumula documentos en memoria (en nuestro caso hasta `ram_buffer_mb = 256`), los
   invierte y, cuando se llena el búfer o se hace `commit()`, escribe un segmento nuevo.
2. Los segmentos nunca se modifican después de escritos ("file names are never re-used"). Un borrado
   solo marca el documento en un archivo `.liv`.
3. La política de fusión (`TieredMergePolicy`: 10 segmentos por nivel, segmento máximo de 5 GB)
   junta segmentos pequeños en otros más grandes en segundo plano.
4. `segments_N` es el **punto de confirmación**: lista qué segmentos forman el índice en el commit `N`.

Con 20 hilos y 256 MB de búfer, la colección (29 406 documentos) queda primero en varios segmentos.
El indexador termina con `forceMerge(1)` (`fusionar_segmentos = si`), así que cada índice final
tiene **un solo segmento**. Eso da el índice más pequeño (un solo diccionario de términos) a cambio
de unos segundos más de indexación (ver RESULTADOS.md, variante `sin_fusionar`).

Los números de documento son internos de cada segmento (empiezan en 0) y pueden cambiar en una
fusión, por eso el `id` de `arana.db` se guarda aparte como campo almacenado.

## 2. Qué guardamos de cada documento

| Campo | Cómo se guarda | Para qué |
|---|---|---|
| `id` | almacenado (no indexado) | id de `arana.db` |
| `url` | almacenado | mostrar el resultado |
| `titulo` | almacenado | mostrar el resultado |
| `texto` | indexado con `PaleoAnalyzer`, `IndexOptions.DOCS_AND_FREQS`, con normas, **no almacenado** | listas invertidas para TF-IDF |

`DOCS_AND_FREQS` guarda, por cada término, qué documentos lo contienen y cuántas veces (tf). Es lo
que necesita TF-IDF. No se guardan posiciones (solo harían falta para consultas de frase), ni
vectores de términos, ni el texto completo (ya está en el repositorio del arañador). Las tres
decisiones van en la misma dirección: la prioridad del profesor es un índice pequeño.

## 3. Archivos que genera (índice `p2_stemming`, 26,4 MB)

Nombres reales del índice (segmento `_l`). El prefijo `_l_Lucene912_0` indica que esos archivos los
escribe el formato de postings `Lucene912` del campo `texto`. Los bytes varían menos de 0,1 % entre
corridas (con varios hilos el orden de los documentos cambia; ver RESULTADOS.md, nota 3).

| Archivo | Bytes | % | Qué guarda |
|---|---:|---:|---|
| `_l_Lucene912_0.doc` | 20 002 056 | 75,8 | **Listas de postings**: id de documento (como diferencia con el anterior) y frecuencia, en bloques de 128, más datos de salto e impactos |
| `_l_Lucene912_0.tim` | 4 795 811 | 18,2 | **Diccionario de términos**: los términos en bloques, con su df, cf y el puntero a su lista en `.doc` |
| `_l.fdt` | 1 403 628 | 5,3 | Campos almacenados (`id`, `url`, `titulo`) comprimidos con DEFLATE |
| `_l_Lucene912_0.tip` | 145 563 | 0,6 | **Índice del diccionario**: un FST de prefijos que lleva al bloque de `.tim` |
| `_l.nvd` | 29 465 | 0,1 | Normas: longitud del campo `texto` de cada documento, 1 byte por documento |
| `_l.si`, `_l.fnm` | 718 | 0,0 | Información del segmento y de los campos |
| `_l.fdx`, `_l.fdm` | 293 | 0,0 | Dónde empieza cada bloque comprimido de `.fdt` y sus metadatos |
| `_l_Lucene912_0.tmd`, `.psm`, `_l.nvm` | 423 | 0,0 | Metadatos del diccionario, de los postings y de las normas |
| `segments_2` | 155 | 0,0 | Punto de confirmación |
| `write.lock` | 0 | 0,0 | Candado: impide dos `IndexWriter` sobre la misma carpeta |

No aparecen `.pos`/`.pay` (posiciones y offsets: no se indexan), `.tvx`/`.tvd` (vectores de
términos), `.dvd`/`.dvm` (doc values) ni `.liv` (no hay borrados). Con `archivo_compuesto = si`, todo
el segmento se empaqueta en `.cfs` + `.cfe` (un "archivo virtual"); el tamaño es el mismo, por eso se
dejó en `no`, para que se vea cada archivo.

Lo que pesa son las **listas de postings (76 %)** y el **diccionario (18 %)**; es el mismo reparto
que se espera del índice propio (vocabulario + listas de ocurrencias).

## 4. Diccionario de términos (`.tim`, `.tip`, `.tmd`)

Lo escribe `Lucene90BlockTreeTermsWriter` (el "block tree"):

- Los términos se ordenan por bytes y se agrupan en **bloques de 25 a 48 términos** que comparten un
  prefijo (`DEFAULT_MIN_BLOCK_SIZE = 25`, `DEFAULT_MAX_BLOCK_SIZE = 48`). Dentro de un bloque solo
  se escribe el **sufijo** de cada término, así que el prefijo común se guarda una sola vez. Si un
  prefijo tiene demasiados términos, el bloque se parte en *floor blocks*.
- Por cada término el bloque guarda sus estadísticas: `DocFreq` (VInt) y `TotalTermFreq` codificado
  como `TotalTermFreq − DocFreq` (casi siempre un número pequeño), y los metadatos para llegar a su
  lista: la diferencia de puntero en `.doc` respecto al término anterior.
- **Término en un solo documento** (*SingletonDocID*): si df = 1, en lugar de un puntero a `.doc` se
  guarda el id del documento directamente en el diccionario. En nuestra colección esto es muy común:
  por la ley de Zipf, el **58 %** de los 574 077 términos de `p2_stemming` aparecen en un solo
  documento (56,5 % en `p1_base`, 57,6 % en `p3_completo`), y esos términos no ocupan nada en `.doc`.
- `.tip` es un **FST** (transductor de estados finitos, un autómata con prefijos y sufijos
  compartidos) por campo, que va de un prefijo al bloque de `.tim` que lo contiene. Es pequeño
  (145 KB) y se carga en memoria: buscar un término cuesta recorrer el FST y leer un bloque.
- `.tmd` guarda las estadísticas del campo: cantidad de términos, `SumDocFreq` (total de postings),
  `SumTotalTermFreq` (total de ocurrencias), `DocCount`, término mínimo y máximo. De ahí salen los
  conteos de `estadisticas-lucene`.

## 5. Compresión de las listas (`.doc`)

Formato `Lucene912PostingsFormat` (`BLOCK_SIZE = 128`):

1. **Diferencias (d-gaps).** Los ids de documento de una lista van ordenados, así que se guarda la
   diferencia con el anterior: `3, 7, 11, 40` → `3, 4, 4, 29`. Los números quedan pequeños.
2. **Bloques empaquetados de 128.** Cada grupo de 128 diferencias se empaqueta con el número de bits
   que necesita el mayor de ellos (*frame of reference*): si el mayor cabe en 5 bits, los 128 usan
   5 bits. Las frecuencias se empaquetan igual, pero con *patching* (los pocos valores grandes se
   guardan aparte para que no obliguen a usar más bits en todo el bloque, la idea de PFOR). Un
   bloque donde todos los valores son iguales se codifica de forma especial.
3. **Cola en VInt.** Lo que sobra al final (menos de 128) va en *VInt* (7 bits por byte). Ahí el
   documento y la frecuencia se juntan en un número: `DocDelta·2 + (tf == 1 ? 1 : 0)`; si es impar,
   tf = 1 y no se escribe nada más. Ejemplo de la documentación: un término 1 vez en el documento 7
   y 3 veces en el 11 se guarda como `15, 8, 3`. En nuestra colección el **98 %** de los términos
   tiene df < 128, así que sus listas son solo cola VInt; los bloques empaquetados los usan los
   términos frecuentes, que son los que concentran casi todos los postings.
4. **Saltos e impactos.** Hay datos de salto cada 128 documentos (nivel 0) y cada 4 096 (nivel 1,
   `LEVEL1_NUM_DOCS = 4096`) para que `advance()` no tenga que leer toda la lista. Como se guardan
   frecuencias, los saltos llevan también **impactos** (pares frecuencia/norma más competitivos), que
   permiten saltar bloques que no pueden entrar en el top-k (*block-max WAND*).

Comparación con la teoría del curso: es la misma idea de Manning et al. (2008, cap. 5): guardar
diferencias en lugar de ids y codificarlas con longitud variable. Lucene agrega el empaquetado por
bloques de 128, que se decodifica mucho más rápido que VInt número por número.

## 6. Campos almacenados (`.fdt`, `.fdx`, `.fdm`)

`Lucene90StoredFieldsFormat`, elegido con `compresion_almacenados`:

- `compresion` → `Mode.BEST_COMPRESSION`: DEFLATE en bloques de 48 KB con diccionarios compartidos.
- `velocidad` → `Mode.BEST_SPEED` (el valor por defecto de Lucene): LZ4 en bloques de 8 KB.

Se eligió `compresion` porque el profesor prioriza el tamaño y estos campos solo se leen para mostrar
los 10 resultados de una consulta. La diferencia real está en RESULTADOS.md (variante `lz4`).

## 7. Normas (`.nvd`, `.nvm`)

La norma es la **longitud del campo** `texto` (cantidad de términos que dejó el analizador) de cada
documento, comprimida a 1 byte con `SmallFloat.intToByte4` (un flotante de 4 bits de mantisa: es
exacta para longitudes pequeñas y aproximada para las grandes). La calcula `Similarity.computeNorm`
en la clase base, **igual para TF-IDF y para BM25**. Por eso la función de pesos que se elige al
indexar no cambia el índice: con un solo hilo, el índice `bm25` y el `clasica` tienen todos los
archivos del mismo tamaño y solo difieren en unos 20 bytes por archivo (el identificador aleatorio
del segmento y la suma de verificación; RESULTADOS.md, nota 2). Los pesos se calculan al consultar,
a partir de tf, df, `docCount` y la norma.

`Lucene90NormsFormat` usa el mínimo de bytes que necesita el rango de valores: con 29 406
documentos, `.nvd` mide 29 465 bytes, un byte por documento más el encabezado.

## 8. Fórmula de pesos

**Por defecto Lucene usa BM25** (`IndexSearcher.getDefaultSimilarity()` crea un `BM25Similarity`, y
`IndexWriterConfig` toma esa misma). El enunciado pide TF-IDF, así que el indexador fija
`ClassicSimilarity` (`similitud = clasica`), que es la implementación TF-IDF de Lucene.

**ClassicSimilarity (TF-IDF de Lucene)**, para una consulta `q` y un documento `d`:

```
score(q, d) = Σ_{t ∈ q}  tf(t, d) · idf(t)² · boost(t) · norm(t, d)

tf(t, d)   = √freq
idf(t)     = 1 + ln( (N + 1) / (df + 1) )        N = documentos con el campo (docCount)
norm(t, d) = 1 / √(longitud del campo)
```

Diferencias con el TF-IDF de los libros (`tf · log(N/df)` y coseno): la raíz suaviza tf, el `+1`
evita que un término presente en todos los documentos tenga peso 0, idf se eleva al cuadrado
(aparece del lado de la consulta y del documento), y la norma es por longitud, no la norma euclidiana
del vector.

**BM25Similarity (por defecto)**: `k1 = 1,2`, `b = 0,75`,

```
idf(t) = ln( 1 + (N − df + 0,5) / (df + 0,5) )
score  = Σ idf(t) · freq·(k1+1) / ( freq + k1·(1 − b + b·longitud/longitud_promedio) )
```

con `longitud_promedio = SumTotalTermFreq / docCount`. BM25 satura tf (pasar de 50 a 100
apariciones casi no suma) y normaliza por la longitud promedio. La documentación de
`ClassicSimilarity` recomienda BM25 porque "generalmente se considera superior a TF-IDF"; lo
dejamos documentado como alternativa para la defensa.

## 9. Diferencias con el índice propio (para la sección de comparación)

| Aspecto | Índice propio (Python) | Lucene 9.12.1 |
|---|---|---|
| Normalización | `paleonorm` | `PaleoAnalyzer` (mismos perfiles y recursos; vocabulario idéntico en los 3 perfiles sobre los 29 406 documentos) |
| Archivos | uno binario, formato propio | un segmento = ~13 archivos (o `.cfs`) |
| Diccionario | (según el diseño de Luis Diego) | block tree: bloques de 25–48 términos con prefijo compartido + FST en memoria |
| Listas | (según el diseño) | d-gaps, bloques de 128 empaquetados por bits, cola VInt, saltos e impactos |
| Pesos | TF-IDF calculado y guardado al indexar | no guarda pesos: guarda tf, df y la norma; el peso se calcula al consultar |
| Actualización | se reconstruye todo | segmentos nuevos + fusión; borrados en `.liv` |
| Concurrencia | (según el diseño) | 20 hilos analizan en paralelo y escriben al mismo `IndexWriter` |

## Fuentes

- The Apache Software Foundation. *Apache Lucene 9.12.0 API*: paquete `org.apache.lucene.codecs.lucene912` (resumen de archivos del índice), `Lucene912PostingsFormat`, `Lucene90BlockTreeTermsWriter`, `Lucene90StoredFieldsFormat`, `Lucene90NormsFormat`, `TFIDFSimilarity`, `ClassicSimilarity`, `BM25Similarity`, `TieredMergePolicy`. https://lucene.apache.org/core/9_12_0/
- Manning, C. D., Raghavan, P. y Schütze, H. (2008). *Introduction to Information Retrieval*, cap. 5 (compresión de índices) y cap. 6 (TF-IDF). Cambridge University Press.
- Robertson, S. E., Walker, S., Jones, S., Hancock-Beaulieu, M. y Gatford, M. (1994). Okapi at TREC-3. *TREC-3*.
- Zukowski, M., Héman, S., Nes, N. y Boncz, P. (2006). Super-scalar RAM-CPU cache compression. *ICDE 2006* (PFOR).
- Ding, S. y Suel, T. (2011). Faster top-k document retrieval using block-max indexes. *SIGIR 2011*.
