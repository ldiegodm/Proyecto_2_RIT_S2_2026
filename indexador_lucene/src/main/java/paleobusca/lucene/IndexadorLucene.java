package paleobusca.lucene;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.lucene.codecs.lucene912.Lucene912Codec;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.FieldType;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.index.IndexOptions;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.TieredMergePolicy;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.search.similarities.ClassicSimilarity;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import paleobusca.normalizacion.PaleoAnalyzer;

/**
 * Indexador de PaleoBusca con Apache Lucene. Recorre la coleccion del proyecto 1 y construye un
 * indice por cada perfil de normalizacion, usando PaleoAnalyzer (la misma normalizacion que el
 * indexador propio). Es un programa aparte del arañador y se puede ejecutar en cualquier momento.
 *
 * <pre>
 *   indexar-lucene [--conf indexador.conf] [--perfil RUTA.conf]... [--datos DIR] [--salida DIR]
 *                  [--hilos N] [--max-docs N] [--equipo TEXTO] [--set seccion.clave=valor]...
 * </pre>
 *
 * Campos de cada documento Lucene:
 * <ul>
 *   <li>{@code id}, {@code url}, {@code titulo}: almacenados, no indexados (equivalen a la tabla de
 *       documentos del indice propio);</li>
 *   <li>{@code texto}: el .txt completo, analizado con PaleoAnalyzer e indexado con documento y
 *       frecuencia (o tambien posiciones), con norma de longitud; no se almacena.</li>
 * </ul>
 */
public final class IndexadorLucene {

    public static final String CAMPO_TEXTO = "texto";

    public static void main(String[] args) throws Exception {
        Path conf = Path.of("indexador.conf");
        List<Path> perfiles = new ArrayList<>();
        List<String> cambios = new ArrayList<>();
        String datos = null, salida = null, equipo = null;
        Integer hilos = null, maxDocs = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--conf" -> conf = Path.of(args[++i]);
                case "--perfil" -> perfiles.add(Path.of(args[++i]));
                case "--datos" -> datos = args[++i];
                case "--salida" -> salida = args[++i];
                case "--hilos" -> hilos = Integer.parseInt(args[++i]);
                case "--max-docs" -> maxDocs = Integer.parseInt(args[++i]);
                case "--equipo" -> equipo = args[++i];
                case "--set" -> cambios.add(args[++i]);
                case "-h", "--help" -> {
                    System.out.println("uso: indexar-lucene [--conf indexador.conf] [--perfil RUTA.conf]... [--datos DIR]"
                            + " [--salida DIR] [--hilos N] [--max-docs N] [--equipo TEXTO] [--set seccion.clave=valor]...");
                    return;
                }
                default -> {
                    System.err.println("argumento desconocido: " + args[i]);
                    System.exit(2);
                }
            }
        }
        ConfigIndexador c = ConfigIndexador.desdeArchivo(conf, cambios);
        if (!perfiles.isEmpty()) c.perfiles = perfiles;
        if (datos != null) c.datos = Path.of(datos).toAbsolutePath().normalize();
        if (salida != null) c.salida = Path.of(salida).toAbsolutePath().normalize();
        if (hilos != null) c.hilos = hilos;
        if (maxDocs != null) c.maxDocs = maxDocs;
        if (equipo != null) c.equipo = equipo;
        if (c.perfiles.isEmpty()) {
            System.err.println("No hay perfiles: defina [indexador] perfiles o use --perfil");
            System.exit(2);
        }

        Coleccion coleccion = new Coleccion(c.datos, c.baseDatos);
        System.out.printf("Coleccion: %s%nSalida:    %s%nHilos:     %d%n%n", coleccion.baseDatos(), c.salida, c.hilosEfectivos());
        for (Path perfil : c.perfiles) {
            Medicion m = indexar(c, coleccion, perfil);
            m.imprimir(System.out);
            m.guardar(c.salida);
        }
    }

    /** Construye el indice de un perfil y devuelve sus mediciones. */
    public static Medicion indexar(ConfigIndexador c, Coleccion coleccion, Path perfilConf) throws Exception {
        long t0 = System.nanoTime();
        PaleoAnalyzer analyzer = PaleoAnalyzer.desdeArchivo(perfilConf);
        String nombre = analyzer.config().nombre;
        long tPerfil = System.nanoTime();

        List<Coleccion.Documento> docs = coleccion.documentos(c.maxDocs);
        long tBd = System.nanoTime();

        Path dirIndice = c.salida.resolve(nombre);
        borrarContenido(dirIndice);
        Files.createDirectories(dirIndice);

        Medicion m = new Medicion();
        m.perfil = nombre;
        m.config = c;
        m.indice = dirIndice;
        m.fecha = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 19);
        System.out.printf("== %s: %d documentos -> %s%n", nombre, docs.size(), dirIndice);

        AtomicInteger siguiente = new AtomicInteger();
        AtomicInteger hechos = new AtomicInteger();
        AtomicInteger faltantes = new AtomicInteger();
        FieldType tipoTexto = tipoTexto(c.posiciones);

        try (Directory dir = FSDirectory.open(dirIndice);
             IndexWriter writer = new IndexWriter(dir, configuracionEscritor(c, analyzer))) {
            int nHilos = Math.min(c.hilosEfectivos(), Math.max(1, docs.size()));
            ExecutorService pool = Executors.newFixedThreadPool(nHilos);
            List<Future<?>> tareas = new ArrayList<>();
            for (int h = 0; h < nHilos; h++) {
                tareas.add(pool.submit(() -> {
                    for (int i; (i = siguiente.getAndIncrement()) < docs.size(); ) {
                        Coleccion.Documento d = docs.get(i);
                        String texto = coleccion.texto(d);
                        if (texto == null) {
                            faltantes.incrementAndGet();
                            texto = "";
                        }
                        writer.addDocument(documento(d, texto, tipoTexto));
                        int n = hechos.incrementAndGet();
                        if (n % 5000 == 0) System.out.printf("   %,d documentos%n", n);
                    }
                    return null;
                }));
            }
            pool.shutdown();
            for (Future<?> f : tareas) f.get();
            long tAgregar = System.nanoTime();

            writer.commit();
            long tCommit = System.nanoTime();
            if (c.fusionarSegmentos) {
                writer.forceMerge(1);
                writer.commit();
            }
            long tFusion = System.nanoTime();

            m.documentos = docs.size();
            m.faltantes = faltantes.get();
            m.segAnalizador = seg(t0, tPerfil);
            m.segBaseDatos = seg(tPerfil, tBd);
            m.segAgregar = seg(tBd, tAgregar);
            m.segCommit = seg(tAgregar, tCommit);
            m.segFusion = seg(tCommit, tFusion);
        }
        m.segTotal = seg(t0, System.nanoTime());
        analyzer.close();

        EstadisticasLucene.Resumen r = EstadisticasLucene.resumir(dirIndice);
        m.resumen = r;
        return m;
    }

    static IndexWriterConfig configuracionEscritor(ConfigIndexador c, PaleoAnalyzer analyzer) {
        IndexWriterConfig iwc = new IndexWriterConfig(analyzer);
        iwc.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
        iwc.setRAMBufferSizeMB(c.ramBufferMb);
        iwc.setCodec(new Lucene912Codec(c.compresionMaxima ? Lucene912Codec.Mode.BEST_COMPRESSION : Lucene912Codec.Mode.BEST_SPEED));
        // TF-IDF clasico de Lucene; el valor por defecto de Lucene seria BM25Similarity
        iwc.setSimilarity(c.similitudClasica ? new ClassicSimilarity() : new BM25Similarity());
        iwc.setUseCompoundFile(c.archivoCompuesto);
        TieredMergePolicy mp = new TieredMergePolicy();
        mp.setNoCFSRatio(c.archivoCompuesto ? 1.0 : 0.0);
        if (c.archivoCompuesto) mp.setMaxCFSSegmentSizeMB(Double.POSITIVE_INFINITY);
        iwc.setMergePolicy(mp);
        return iwc;
    }

    static FieldType tipoTexto(boolean posiciones) {
        FieldType t = new FieldType();
        t.setTokenized(true);
        t.setStored(false);
        t.setOmitNorms(false);
        t.setStoreTermVectors(false);
        t.setIndexOptions(posiciones ? IndexOptions.DOCS_AND_FREQS_AND_POSITIONS : IndexOptions.DOCS_AND_FREQS);
        t.freeze();
        return t;
    }

    static Document documento(Coleccion.Documento d, String texto, FieldType tipoTexto) {
        Document doc = new Document();
        doc.add(new StoredField("id", d.id()));
        doc.add(new StoredField("url", d.url()));
        doc.add(new StoredField("titulo", d.titulo()));
        doc.add(new Field(CAMPO_TEXTO, texto, tipoTexto));
        return doc;
    }

    private static void borrarContenido(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.toList()) {
                if (Files.isDirectory(p)) throw new IOException("La carpeta del indice tiene subcarpetas, no se borra: " + dir);
                Files.delete(p);
            }
        }
    }

    private static double seg(long desde, long hasta) {
        return (hasta - desde) / 1e9;
    }

    // ------------------------------------------------------------------ mediciones

    /** Mediciones de una corrida: tiempos, tamanos y conteos del indice. */
    public static final class Medicion {
        String perfil, fecha;
        ConfigIndexador config;
        Path indice;
        int documentos, faltantes;
        double segAnalizador, segBaseDatos, segAgregar, segCommit, segFusion, segTotal;
        EstadisticasLucene.Resumen resumen;

        void imprimir(java.io.PrintStream out) {
            EstadisticasLucene.Resumen r = resumen;
            out.printf(Locale.ROOT, """
                       documentos        %,d (sin .txt: %d)
                       terminos          %,d
                       postings          %,d   (pares termino-documento)
                       ocurrencias       %,d   (suma de tf)
                       tamano en disco   %,d bytes (%.1f MB), %d segmento(s)
                       tiempo total      %.2f s  (cargar perfil %.2f, BD %.2f, analizar y agregar %.2f, commit %.2f, fusion %.2f)
                       velocidad         %.0f documentos/s

                    """, documentos, faltantes, r.terminos, r.postings, r.ocurrencias, r.bytesTotal,
                    r.bytesTotal / 1048576.0, r.segmentos, segTotal, segAnalizador, segBaseDatos, segAgregar,
                    segCommit, segFusion, documentos / segTotal);
        }

        /** Agrega una fila a <salida>/mediciones.csv (se crea con encabezado si no existe). */
        void guardar(Path salida) throws IOException {
            Path csv = salida.resolve("mediciones.csv");
            boolean nuevo = !Files.exists(csv);
            EstadisticasLucene.Resumen r = resumen;
            ConfigIndexador c = config;
            String fila = String.join(",",
                    fecha, perfil, str(documentos), str(faltantes), str(r.terminos), str(r.postings), str(r.ocurrencias),
                    str(r.bytesTotal), str(r.segmentos), f(segTotal), f(segAgregar), f(segFusion),
                    c.posiciones ? "posiciones" : "frecuencias", c.fusionarSegmentos ? "si" : "no",
                    c.archivoCompuesto ? "si" : "no", c.compresionMaxima ? "compresion" : "velocidad",
                    c.similitudClasica ? "clasica" : "bm25", str(c.hilosEfectivos()), q(c.equipo));
            String texto = (nuevo ? "fecha,perfil,documentos,sin_txt,terminos,postings,ocurrencias,bytes,segmentos,"
                    + "seg_total,seg_analizar_agregar,seg_fusion,ocurrencias_guardan,fusionar,compuesto,compresion,"
                    + "similitud,hilos,equipo\n" : "") + fila + "\n";
            Files.writeString(csv, texto, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        private static String str(long v) {
            return Long.toString(v);
        }

        private static String f(double v) {
            return String.format(Locale.ROOT, "%.3f", v);
        }

        private static String q(String s) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
    }
}
