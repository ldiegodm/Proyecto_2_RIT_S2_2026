# Indice Lucene: p3_completo

| Medida | Valor |
|---|---:|
| Documentos | 29,406 |
| Terminos (vocabulario) | 625,839 |
| Postings (pares termino-documento) | 12,599,850 |
| Ocurrencias (suma de tf) | 33,982,931 |
| Tamano en disco | 27,607,311 bytes (26.33 MB) |
| Segmentos | 1 |
| Codec | Lucene912 |
| Campo texto | DOCS_AND_FREQS, con normas |

## Tamano por tipo de archivo

| Extension | Bytes | % | Que guarda |
|---|---:|---:|---|
| doc | 20,684,741 | 74.9 | listas de postings: ids de documento (deltas) y frecuencias, en bloques de 128 comprimidos |
| fdm | 158 | 0.0 | metadatos de los campos almacenados |
| fdt | 1,407,584 | 5.1 | campos almacenados (id, url, titulo) en bloques comprimidos |
| fdx | 138 | 0.0 | indice de los campos almacenados: donde empieza cada bloque |
| fnm | 221 | 0.0 | informacion de los campos: nombre, opciones de indexacion, si tiene normas |
| lock | 0 | 0.0 | candado de escritura (vacio) |
| nvd | 29,465 | 0.1 | normas: longitud del campo texto de cada documento, codificada en 1 byte |
| nvm | 103 | 0.0 | metadatos de las normas |
| psm | 104 | 0.0 | metadatos de las listas de postings |
| segments | 155 | 0.0 | punto de confirmacion (commit): que segmentos forman el indice |
| si | 497 | 0.0 | informacion del segmento: version, cantidad de documentos, codec, lista de archivos |
| tim | 5,324,878 | 19.3 | diccionario de terminos: bloques de terminos con prefijo comun, df, cf y punteros a postings |
| tip | 159,051 | 0.6 | indice del diccionario de terminos: FST de prefijos que lleva al bloque de .tim |
| tmd | 216 | 0.0 | metadatos del diccionario de terminos |

## Archivos

| Archivo | Bytes |
|---|---:|
| _l.fdm | 158 |
| _l.fdt | 1,407,584 |
| _l.fdx | 138 |
| _l.fnm | 221 |
| _l.nvd | 29,465 |
| _l.nvm | 103 |
| _l.si | 497 |
| _l_Lucene912_0.doc | 20,684,741 |
| _l_Lucene912_0.psm | 104 |
| _l_Lucene912_0.tim | 5,324,878 |
| _l_Lucene912_0.tip | 159,051 |
| _l_Lucene912_0.tmd | 216 |
| segments_2 | 155 |
| write.lock | 0 |

## Segmentos

- _l: 29,406 documentos, 27,607,156 bytes, compuesto=no, codec=Lucene912

## 25 terminos con mas documentos

| Termino | df | cf |
|---|---:|---:|
| fossil | 20,183 | 191,419 |
| new | 17,712 | 137,123 |
| find | 17,700 | 85,466 |
| use | 17,656 | 97,280 |
| one | 16,496 | 77,644 |
| species | 16,163 | 170,639 |
| include | 15,846 | 74,942 |
| time | 15,565 | 68,670 |
| also | 15,492 | 75,788 |
| early | 15,219 | 101,498 |
| can | 14,948 | 59,349 |
| first | 14,929 | 59,711 |
| know | 14,856 | 61,323 |
| make | 14,457 | 40,726 |
| may | 13,573 | 63,538 |
| science | 13,509 | 58,773 |
| study | 13,426 | 77,871 |
| like | 13,373 | 48,644 |
| large | 13,364 | 73,902 |
| two | 12,905 | 63,601 |
| long | 12,780 | 53,325 |
| content | 12,656 | 21,168 |
| year | 12,651 | 45,433 |
| part | 12,495 | 61,651 |
| group | 12,478 | 64,323 |

## Palabras de muestra

| Palabra | Termino | df | cf |
|---|---|---:|---:|
| dinosaur | dinosaur | 11,986 | 117,632 |
| dinosaurs | dinosaur | 11,986 | 117,632 |
| fossil | fossil | 20,183 | 191,419 |
| fossils | fossil | 20,183 | 191,419 |
| Tyrannosaurus rex | tyrannosaurus_rex | 3,361 | 11,722 |
| T. rex | tyrannosaurus_rex | 3,361 | 11,722 |
| palaeontology | paleontology | 10,141 | 44,923 |
| paleontology | paleontology | 10,141 | 44,923 |
| Cretaceous | cretaceous | 9,327 | 76,025 |
| extinction | extinction | 4,932 | 29,185 |
| teeth | tooth | 7,446 | 56,273 |
| bones | bone | 8,287 | 63,959 |
| species | species | 16,163 | 170,639 |
| found | find | 17,700 | 85,466 |
| 66 million years ago | 66ma | 1,910 | 3,827 |
| Triceratops | triceratops | 894 | 2,979 |
| feathers | feather | 2,011 | 13,176 |
| museum | museum | 11,050 | 54,843 |

Vocabulario escrito en ..\indices\comparacion\p3_completo_lucene.tsv
