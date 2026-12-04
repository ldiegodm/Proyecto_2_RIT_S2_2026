# Indice Lucene: p2_stemming

| Medida | Valor |
|---|---:|
| Documentos | 29,406 |
| Terminos (vocabulario) | 574,077 |
| Postings (pares termino-documento) | 12,296,561 |
| Ocurrencias (suma de tf) | 34,337,146 |
| Tamano en disco | 26,378,112 bytes (25.16 MB) |
| Segmentos | 1 |
| Codec | Lucene912 |
| Campo texto | DOCS_AND_FREQS, con normas |

## Tamano por tipo de archivo

| Extension | Bytes | % | Que guarda |
|---|---:|---:|---|
| doc | 20,002,056 | 75.8 | listas de postings: ids de documento (deltas) y frecuencias, en bloques de 128 comprimidos |
| fdm | 159 | 0.0 | metadatos de los campos almacenados |
| fdt | 1,403,628 | 5.3 | campos almacenados (id, url, titulo) en bloques comprimidos |
| fdx | 134 | 0.0 | indice de los campos almacenados: donde empieza cada bloque |
| fnm | 221 | 0.0 | informacion de los campos: nombre, opciones de indexacion, si tiene normas |
| lock | 0 | 0.0 | candado de escritura (vacio) |
| nvd | 29,465 | 0.1 | normas: longitud del campo texto de cada documento, codificada en 1 byte |
| nvm | 103 | 0.0 | metadatos de las normas |
| psm | 104 | 0.0 | metadatos de las listas de postings |
| segments | 155 | 0.0 | punto de confirmacion (commit): que segmentos forman el indice |
| si | 497 | 0.0 | informacion del segmento: version, cantidad de documentos, codec, lista de archivos |
| tim | 4,795,811 | 18.2 | diccionario de terminos: bloques de terminos con prefijo comun, df, cf y punteros a postings |
| tip | 145,563 | 0.6 | indice del diccionario de terminos: FST de prefijos que lleva al bloque de .tim |
| tmd | 216 | 0.0 | metadatos del diccionario de terminos |

## Archivos

| Archivo | Bytes |
|---|---:|
| _l.fdm | 159 |
| _l.fdt | 1,403,628 |
| _l.fdx | 134 |
| _l.fnm | 221 |
| _l.nvd | 29,465 |
| _l.nvm | 103 |
| _l.si | 497 |
| _l_Lucene912_0.doc | 20,002,056 |
| _l_Lucene912_0.psm | 104 |
| _l_Lucene912_0.tim | 4,795,811 |
| _l_Lucene912_0.tip | 145,563 |
| _l_Lucene912_0.tmd | 216 |
| segments_2 | 155 |
| write.lock | 0 |

## Segmentos

- _l: 29,406 documentos, 26,377,957 bytes, compuesto=no, codec=Lucene912

## 25 terminos con mas documentos

| Termino | df | cf |
|---|---:|---:|
| fossil | 20,443 | 206,123 |
| use | 17,820 | 100,024 |
| new | 17,603 | 136,465 |
| one | 16,497 | 77,646 |
| year | 16,493 | 87,159 |
| speci | 16,169 | 171,191 |
| includ | 15,846 | 74,991 |
| time | 15,584 | 68,834 |
| also | 15,493 | 75,791 |
| found | 15,226 | 64,231 |
| like | 15,023 | 67,988 |
| first | 14,942 | 59,997 |
| can | 14,935 | 59,201 |
| may | 14,610 | 71,496 |
| relat | 14,035 | 63,727 |
| earli | 13,717 | 83,271 |
| known | 13,625 | 54,635 |
| research | 13,615 | 59,567 |
| natur | 13,510 | 62,814 |
| scienc | 13,510 | 58,778 |
| studi | 13,441 | 78,074 |
| histori | 13,274 | 46,386 |
| two | 12,905 | 63,591 |
| part | 12,750 | 64,636 |
| content | 12,710 | 21,291 |

## Palabras de muestra

| Palabra | Termino | df | cf |
|---|---|---:|---:|
| dinosaur | dinosaur | 11,943 | 115,296 |
| dinosaurs | dinosaur | 11,943 | 115,296 |
| fossil | fossil | 20,443 | 206,123 |
| fossils | fossil | 20,443 | 206,123 |
| Tyrannosaurus rex | tyrannosaurus | 2,058 | 5,812 |
| Tyrannosaurus rex | rex | 3,572 | 13,087 |
| T. rex | rex | 3,572 | 13,087 |
| palaeontology | palaeontolog | 5,024 | 17,008 |
| paleontology | paleontolog | 8,841 | 38,617 |
| Cretaceous | cretac | 9,487 | 79,237 |
| extinction | extinct | 10,854 | 59,034 |
| teeth | teeth | 6,569 | 35,658 |
| bones | bone | 8,287 | 63,959 |
| species | speci | 16,169 | 171,191 |
| found | found | 15,226 | 64,231 |
| 66 million years ago | 66 | 3,642 | 8,273 |
| 66 million years ago | million | 11,619 | 49,644 |
| 66 million years ago | year | 16,493 | 87,159 |
| 66 million years ago | ago | 9,008 | 25,478 |
| Triceratops | triceratops | 911 | 3,148 |
| feathers | feather | 2,011 | 13,176 |
| museum | museum | 11,946 | 61,459 |

Vocabulario escrito en ..\indices\comparacion\p2_stemming_lucene.tsv
