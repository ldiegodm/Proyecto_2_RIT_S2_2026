# Indice Lucene: p1_base

| Medida | Valor |
|---|---:|
| Documentos | 29,406 |
| Terminos (vocabulario) | 628,586 |
| Postings (pares termino-documento) | 14,471,645 |
| Ocurrencias (suma de tf) | 37,207,900 |
| Tamano en disco | 30,620,668 bytes (29.20 MB) |
| Segmentos | 1 |
| Codec | Lucene912 |
| Campo texto | DOCS_AND_FREQS, con normas |

## Tamano por tipo de archivo

| Extension | Bytes | % | Que guarda |
|---|---:|---:|---|
| doc | 23,661,534 | 77.3 | listas de postings: ids de documento (deltas) y frecuencias, en bloques de 128 comprimidos |
| fdm | 159 | 0.0 | metadatos de los campos almacenados |
| fdt | 1,401,487 | 4.6 | campos almacenados (id, url, titulo) en bloques comprimidos |
| fdx | 134 | 0.0 | indice de los campos almacenados: donde empieza cada bloque |
| fnm | 221 | 0.0 | informacion de los campos: nombre, opciones de indexacion, si tiene normas |
| lock | 0 | 0.0 | candado de escritura (vacio) |
| nvd | 29,465 | 0.1 | normas: longitud del campo texto de cada documento, codificada en 1 byte |
| nvm | 103 | 0.0 | metadatos de las normas |
| psm | 104 | 0.0 | metadatos de las listas de postings |
| segments | 155 | 0.0 | punto de confirmacion (commit): que segmentos forman el indice |
| si | 497 | 0.0 | informacion del segmento: version, cantidad de documentos, codec, lista de archivos |
| tim | 5,366,343 | 17.5 | diccionario de terminos: bloques de terminos con prefijo comun, df, cf y punteros a postings |
| tip | 160,250 | 0.5 | indice del diccionario de terminos: FST de prefijos que lleva al bloque de .tim |
| tmd | 216 | 0.0 | metadatos del diccionario de terminos |

## Archivos

| Archivo | Bytes |
|---|---:|
| _l.fdm | 159 |
| _l.fdt | 1,401,487 |
| _l.fdx | 134 |
| _l.fnm | 221 |
| _l.nvd | 29,465 |
| _l.nvm | 103 |
| _l.si | 497 |
| _l_Lucene912_0.doc | 23,661,534 |
| _l_Lucene912_0.psm | 104 |
| _l_Lucene912_0.tim | 5,366,343 |
| _l_Lucene912_0.tip | 160,250 |
| _l_Lucene912_0.tmd | 216 |
| segments_2 | 155 |
| write.lock | 0 |

## Segmentos

- _l: 29,406 documentos, 30,620,513 bytes, compuesto=no, codec=Lucene912

## 25 terminos con mas documentos

| Termino | df | cf |
|---|---:|---:|
| from | 24,841 | 381,152 |
| have | 19,470 | 145,501 |
| more | 18,553 | 92,451 |
| has | 17,714 | 82,602 |
| new | 17,603 | 136,459 |
| about | 17,473 | 60,995 |
| fossil | 17,110 | 120,438 |
| which | 16,715 | 107,817 |
| other | 16,628 | 80,717 |
| one | 16,284 | 74,519 |
| been | 16,221 | 89,302 |
| species | 16,163 | 170,639 |
| were | 15,601 | 123,967 |
| also | 15,492 | 75,788 |
| its | 15,186 | 76,361 |
| found | 15,022 | 63,479 |
| can | 14,932 | 59,163 |
| first | 14,923 | 59,662 |
| fossils | 14,752 | 74,708 |
| years | 14,676 | 58,554 |
| time | 14,625 | 56,397 |
| may | 14,605 | 71,421 |
| most | 14,197 | 60,784 |
| early | 13,717 | 83,267 |
| some | 13,630 | 59,073 |

## Palabras de muestra

| Palabra | Termino | df | cf |
|---|---|---:|---:|
| dinosaur | dinosaur | 9,519 | 61,272 |
| dinosaurs | dinosaurs | 8,859 | 53,877 |
| fossil | fossil | 17,110 | 120,438 |
| fossils | fossils | 14,752 | 74,708 |
| Tyrannosaurus rex | tyrannosaurus | 2,058 | 5,811 |
| Tyrannosaurus rex | rex | 3,563 | 13,032 |
| T. rex | rex | 3,563 | 13,032 |
| palaeontology | palaeontology | 4,498 | 14,832 |
| paleontology | paleontology | 7,631 | 30,089 |
| Cretaceous | cretaceous | 9,480 | 78,219 |
| extinction | extinction | 5,366 | 33,647 |
| teeth | teeth | 6,568 | 35,655 |
| bones | bones | 6,614 | 28,043 |
| species | species | 16,163 | 170,639 |
| found | found | 15,022 | 63,479 |
| 66 million years ago | 66 | 3,662 | 8,319 |
| 66 million years ago | million | 11,197 | 46,215 |
| 66 million years ago | years | 14,676 | 58,554 |
| 66 million years ago | ago | 9,008 | 25,478 |
| Triceratops | triceratops | 911 | 3,147 |
| feathers | feathers | 1,500 | 8,329 |
| museum | museum | 11,506 | 56,966 |

Vocabulario escrito en ..\indices\comparacion\p1_base_lucene.tsv
