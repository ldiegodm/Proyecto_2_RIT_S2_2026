package paleobusca.lucene;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.LeafReaderContext;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.SegmentCommitInfo;
import org.apache.lucene.index.SegmentInfos;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import paleobusca.normalizacion.PaleoAnalyzer;
import paleobusca.normalizacion.Tokenizar;

/**
 * Estadisticas e inspeccion de un indice de Lucene ya construido. Sirve para el documento (tamano por
 * archivo, terminos, postings) y para comparar con el indice propio (frecuencias de palabras de
 * muestra y volcado completo del vocabulario).
 *
 * <pre>
 *   estadisticas-lucene --indice DIR [--perfil RUTA.conf] [--conf indexador.conf] [--muestra "a, b"]
 *                       [--top N] [--vocabulario SALIDA.tsv] [--informe SALIDA.md]
 * </pre>
 *
 * El volcado de vocabulario tiene una linea por termino, ordenado por bytes UTF-8:
 * {@code termino<TAB>df<TAB>cf} (df = documentos que lo contienen, cf = ocurrencias totales).
 */
public final class EstadisticasLucene {

    /** Que guarda cada extension de archivo del codec Lucene912 (Lucene 9.12). */
    static final Map<String, String> EXTENSIONES = new TreeMap<>(Map.ofEntries(
            Map.entry("segments", "punto de confirmacion (commit): que segmentos forman el indice"),
            Map.entry("si", "informacion del segmento: version, cantidad de documentos, codec, lista de archivos"),
            Map.entry("fnm", "informacion de los campos: nombre, opciones de indexacion, si tiene normas"),
            Map.entry("fdt", "campos almacenados (id, url, titulo) en bloques comprimidos"),
            Map.entry("fdx", "indice de los campos almacenados: donde empieza cada bloque"),
            Map.entry("fdm", "metadatos de los campos almacenados"),
            Map.entry("tim", "diccionario de terminos: bloques de terminos con prefijo comun, df, cf y punteros a postings"),
            Map.entry("tip", "indice del diccionario de terminos: FST de prefijos que lleva al bloque de .tim"),
            Map.entry("tmd", "metadatos del diccionario de terminos"),
            Map.entry("doc", "listas de postings: ids de documento (deltas) y frecuencias, en bloques de 128 comprimidos"),
            Map.entry("pos", "posiciones de cada ocurrencia (solo si ocurrencias = posiciones)"),
            Map.entry("pay", "payloads y offsets (no se usan)"),
            Map.entry("psm", "metadatos de las listas de postings"),
            Map.entry("nvd", "normas: longitud del campo texto de cada documento, codificada en 1 byte"),
            Map.entry("nvm", "metadatos de las normas"),
            Map.entry("cfs", "archivo compuesto: todos los archivos del segmento en uno"),
            Map.entry("cfe", "tabla de entradas del archivo compuesto"),
            Map.entry("liv", "documentos borrados"),
            Map.entry("lock", "candado de escritura (vacio)")));

    /** Resumen numerico de un indice. */
    public static final class Resumen {
        public long documentos, terminos, postings, ocurrencias, bytesTotal;
        public int segmentos;
        public Map<String, Long> bytesPorExtension = new TreeMap<>();
        public Map<String, Long> bytesPorArchivo = new TreeMap<>();
        public List<String> infoSegmentos = new ArrayList<>();
        public String opcionesTexto = "";
        public String codec = "";
    }

    public static Resumen resumir(Path dirIndice) throws IOException {
        Resumen r = new Resumen();
        try (Stream<Path> s = Files.list(dirIndice)) {
            for (Path p : s.sorted().toList()) {
                long b = Files.size(p);
                String nombre = p.getFileName().toString();
                r.bytesPorArchivo.put(nombre, b);
                r.bytesPorExtension.merge(extension(nombre), b, Long::sum);
                r.bytesTotal += b;
            }
        }
        try (Directory dir = FSDirectory.open(dirIndice); DirectoryReader reader = DirectoryReader.open(dir)) {
            SegmentInfos infos = SegmentInfos.readLatestCommit(dir);
            r.segmentos = infos.size();
            for (SegmentCommitInfo sci : infos) {
                r.codec = sci.info.getCodec().getName();
                r.infoSegmentos.add(String.format(Locale.ROOT, "%s: %,d documentos, %,d bytes, compuesto=%s, codec=%s",
                        sci.info.name, sci.info.maxDoc(), sci.sizeInBytes(), sci.info.getUseCompoundFile() ? "si" : "no",
                        sci.info.getCodec().getName()));
            }
            r.documentos = reader.numDocs();
            for (LeafReaderContext ctx : reader.leaves()) {
                FieldInfo fi = ctx.reader().getFieldInfos().fieldInfo(IndexadorLucene.CAMPO_TEXTO);
                if (fi != null) {
                    r.opcionesTexto = fi.getIndexOptions() + (fi.omitsNorms() ? ", sin normas" : ", con normas");
                    break;
                }
            }
            Terms terms = MultiTerms.getTerms(reader, IndexadorLucene.CAMPO_TEXTO);
            if (terms != null) {
                r.postings = terms.getSumDocFreq();
                r.ocurrencias = terms.getSumTotalTermFreq();
                TermsEnum te = terms.iterator();
                while (te.next() != null) r.terminos++;
            }
        }
        return r;
    }

    static String extension(String archivo) {
        if (archivo.startsWith("segments")) return "segments";
        if (archivo.equals("write.lock")) return "lock";
        int punto = archivo.lastIndexOf('.');
        return punto < 0 ? archivo : archivo.substring(punto + 1);
    }

    /** Los n terminos con mayor df (empate: orden alfabetico). */
    static List<String[]> masFrecuentes(DirectoryReader reader, int n) throws IOException {
        Terms terms = MultiTerms.getTerms(reader, IndexadorLucene.CAMPO_TEXTO);
        if (terms == null || n <= 0) return List.of();
        Comparator<String[]> orden = Comparator.<String[]>comparingLong(a -> Long.parseLong(a[1]))
                .thenComparing(a -> a[0], Comparator.reverseOrder());
        PriorityQueue<String[]> cola = new PriorityQueue<>(orden);
        TermsEnum te = terms.iterator();
        for (BytesRef t; (t = te.next()) != null; ) {
            cola.add(new String[] {t.utf8ToString(), Long.toString(te.docFreq()), Long.toString(te.totalTermFreq())});
            if (cola.size() > n) cola.poll();
        }
        List<String[]> out = new ArrayList<>(cola);
        out.sort(orden.reversed());
        return out;
    }

    static void volcarVocabulario(DirectoryReader reader, Path salida) throws IOException {
        Terms terms = MultiTerms.getTerms(reader, IndexadorLucene.CAMPO_TEXTO);
        try (BufferedWriter w = Files.newBufferedWriter(salida, StandardCharsets.UTF_8)) {
            if (terms == null) return;
            TermsEnum te = terms.iterator();
            for (BytesRef t; (t = te.next()) != null; ) {
                w.write(t.utf8ToString());
                w.write('\t');
                w.write(Long.toString(te.docFreq()));
                w.write('\t');
                w.write(Long.toString(te.totalTermFreq()));
                w.write('\n');
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path indice = null, perfil = null, conf = null, vocabulario = null, informe = null;
        String muestra = null;
        int top = 20;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--indice" -> indice = Path.of(args[++i]);
                case "--perfil" -> perfil = Path.of(args[++i]);
                case "--conf" -> conf = Path.of(args[++i]);
                case "--muestra" -> muestra = args[++i];
                case "--top" -> top = Integer.parseInt(args[++i]);
                case "--vocabulario" -> vocabulario = Path.of(args[++i]);
                case "--informe" -> informe = Path.of(args[++i]);
                default -> {
                    System.err.println("argumento desconocido: " + args[i]);
                    System.exit(2);
                }
            }
        }
        if (indice == null) {
            System.err.println("uso: estadisticas-lucene --indice DIR [--perfil RUTA.conf] [--conf indexador.conf]"
                    + " [--muestra \"a, b\"] [--top N] [--vocabulario SALIDA.tsv] [--informe SALIDA.md]");
            System.exit(2);
        }
        List<String> palabras = new ArrayList<>();
        if (muestra != null) palabras = ConfigIndexador.lista(muestra);
        else if (conf != null) palabras = ConfigIndexador.desdeArchivo(conf).muestra;

        PrintStream out = informe == null ? System.out
                : new PrintStream(Files.newOutputStream(informe), true, StandardCharsets.UTF_8);
        Resumen r = resumir(indice);
        out.printf(Locale.ROOT, "# Indice Lucene: %s%n%n", indice.getFileName());
        out.printf(Locale.ROOT, "| Medida | Valor |%n|---|---:|%n");
        out.printf(Locale.ROOT, "| Documentos | %,d |%n| Terminos (vocabulario) | %,d |%n", r.documentos, r.terminos);
        out.printf(Locale.ROOT, "| Postings (pares termino-documento) | %,d |%n| Ocurrencias (suma de tf) | %,d |%n", r.postings, r.ocurrencias);
        out.printf(Locale.ROOT, "| Tamano en disco | %,d bytes (%.2f MB) |%n| Segmentos | %d |%n| Codec | %s |%n| Campo texto | %s |%n%n",
                r.bytesTotal, r.bytesTotal / 1048576.0, r.segmentos, r.codec, r.opcionesTexto);

        out.printf("## Tamano por tipo de archivo%n%n| Extension | Bytes | %% | Que guarda |%n|---|---:|---:|---|%n");
        for (Map.Entry<String, Long> e : r.bytesPorExtension.entrySet()) {
            out.printf(Locale.ROOT, "| %s | %,d | %.1f | %s |%n", e.getKey(), e.getValue(),
                    100.0 * e.getValue() / Math.max(1, r.bytesTotal), EXTENSIONES.getOrDefault(e.getKey(), ""));
        }
        out.printf("%n## Archivos%n%n| Archivo | Bytes |%n|---|---:|%n");
        r.bytesPorArchivo.forEach((k, v) -> out.printf(Locale.ROOT, "| %s | %,d |%n", k, v));
        out.printf("%n## Segmentos%n%n");
        r.infoSegmentos.forEach(s -> out.printf("- %s%n", s));

        try (Directory dir = FSDirectory.open(indice); DirectoryReader reader = DirectoryReader.open(dir)) {
            out.printf("%n## %d terminos con mas documentos%n%n| Termino | df | cf |%n|---|---:|---:|%n", top);
            for (String[] t : masFrecuentes(reader, top)) {
                out.printf(Locale.ROOT, "| %s | %,d | %,d |%n", t[0], Long.parseLong(t[1]), Long.parseLong(t[2]));
            }
            if (!palabras.isEmpty()) {
                out.printf("%n## Palabras de muestra%n%n");
                PaleoAnalyzer analyzer = perfil == null ? null : PaleoAnalyzer.desdeArchivo(perfil);
                if (analyzer == null) out.printf("(sin --perfil: las palabras se buscan tal cual, sin normalizar)%n%n");
                out.printf("| Palabra | Termino | df | cf |%n|---|---|---:|---:|%n");
                for (String p : palabras) {
                    List<String> terminos = analyzer == null ? List.of(p) : Tokenizar.terminos(analyzer, p);
                    if (terminos.isEmpty()) out.printf("| %s | (se elimina) | | |%n", p);
                    for (String t : new LinkedHashSet<>(terminos)) {
                        Term term = new Term(IndexadorLucene.CAMPO_TEXTO, t);
                        out.printf(Locale.ROOT, "| %s | %s | %,d | %,d |%n", p, t, reader.docFreq(term), reader.totalTermFreq(term));
                    }
                }
                if (analyzer != null) analyzer.close();
            }
            if (vocabulario != null) {
                volcarVocabulario(reader, vocabulario);
                out.printf("%nVocabulario escrito en %s%n", vocabulario);
            }
        }
        if (informe != null) out.close();
    }
}
