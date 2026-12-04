package paleobusca.lucene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.MultiTerms;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.Terms;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.util.BytesRef;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import paleobusca.normalizacion.PaleoAnalyzer;

/**
 * Comprueba que el indice de Lucene contiene exactamente los terminos esperados de los casos
 * compartidos (normalizacion/pruebas/golden.tsv). A diferencia de GoldenTest (que prueba el
 * analizador solo), aqui cada caso pasa por IndexWriter con la misma configuracion que usa el
 * indexador, y se lee lo que quedo guardado en el indice: termino y cantidad de ocurrencias.
 */
class IndiceGoldenTest {

    static final Path NORMALIZACION = Path.of(System.getProperty("normalizacion.dir", "../normalizacion"));
    static final Map<String, PaleoAnalyzer> ANALIZADORES = new HashMap<>();

    static PaleoAnalyzer analizador(String perfil) throws IOException {
        PaleoAnalyzer a = ANALIZADORES.get(perfil);
        if (a == null) {
            a = PaleoAnalyzer.desdeArchivo(NORMALIZACION.resolve("perfiles").resolve(perfil + ".conf"));
            ANALIZADORES.put(perfil, a);
        }
        return a;
    }

    static Stream<Arguments> casos() throws IOException {
        List<Arguments> out = new ArrayList<>();
        int n = 0;
        for (String linea : Files.readAllLines(NORMALIZACION.resolve("pruebas/golden.tsv"), StandardCharsets.UTF_8)) {
            n++;
            if (linea.isEmpty() || linea.startsWith("#") || linea.startsWith("perfil\t")) continue;
            String[] c = linea.split("\t", -1);
            out.add(Arguments.of(n, c[0], c[1].replace("\\n", "\n"), c[2]));
        }
        return out.stream();
    }

    static Map<String, Long> contar(String terminos) {
        Map<String, Long> m = new TreeMap<>();
        for (String t : terminos.split(" ")) if (!t.isEmpty()) m.merge(t, 1L, Long::sum);
        return m;
    }

    static Map<String, Long> vocabulario(DirectoryReader reader) throws IOException {
        Map<String, Long> m = new TreeMap<>();
        Terms terms = MultiTerms.getTerms(reader, IndexadorLucene.CAMPO_TEXTO);
        if (terms == null) return m;
        TermsEnum te = terms.iterator();
        for (BytesRef t; (t = te.next()) != null; ) m.put(t.utf8ToString(), te.totalTermFreq());
        return m;
    }

    @ParameterizedTest(name = "linea {0} - {1}")
    @MethodSource("casos")
    void indiceContieneLosTerminosEsperados(int linea, String perfil, String entrada, String esperado) throws IOException {
        ConfigIndexador c = new ConfigIndexador();
        try (Directory dir = new ByteBuffersDirectory()) {
            try (IndexWriter w = new IndexWriter(dir, IndexadorLucene.configuracionEscritor(c, analizador(perfil)))) {
                w.addDocument(IndexadorLucene.documento(new Coleccion.Documento(1, "u", "t", "x.txt"), entrada,
                        IndexadorLucene.tipoTexto(false)));
            }
            try (DirectoryReader r = DirectoryReader.open(dir)) {
                assertEquals(contar(esperado), vocabulario(r));
            }
        }
    }

    /** Recorrido completo: base SQLite + .txt -> indice en disco -> estadisticas. */
    @Test
    void indexaUnaColeccionPequena(@TempDir Path tmp) throws Exception {
        Path datos = tmp.resolve("datos");
        Files.createDirectories(datos.resolve("repositorio/a.org/00000"));
        String[] textos = {
            "Fossils of Tyrannosaurus rex were found.",
            "The palaeontologists study fossil teeth.",
            "Dinosaurs lived 66 million years ago.",
        };
        try (Connection con = DriverManager.getConnection("jdbc:sqlite:" + datos.resolve("arana.db"))) {
            con.createStatement().execute("CREATE TABLE documentos (id INTEGER PRIMARY KEY, url_original TEXT, "
                    + "titulo TEXT, ruta_archivo_txt TEXT)");
            PreparedStatement st = con.prepareStatement("INSERT INTO documentos VALUES (?, ?, ?, ?)");
            for (int i = 0; i <= textos.length; i++) {
                String ruta = "repositorio/a.org/00000/" + (i + 1) + ".txt";
                if (i < textos.length) Files.writeString(datos.resolve(ruta), textos[i]);
                st.setInt(1, i + 1);
                st.setString(2, "https://a.org/" + (i + 1));
                st.setString(3, "Doc " + (i + 1));
                st.setString(4, ruta);
                st.executeUpdate();
            }
        }
        ConfigIndexador c = new ConfigIndexador();
        c.datos = datos;
        c.salida = tmp.resolve("indices");
        c.hilos = 2;
        IndexadorLucene.Medicion m = IndexadorLucene.indexar(c, new Coleccion(datos, "arana.db"),
                NORMALIZACION.resolve("perfiles/p2_stemming.conf"));
        assertEquals(4, m.documentos);
        assertEquals(1, m.faltantes);
        assertEquals(4, m.resumen.documentos);
        assertEquals(1, m.resumen.segmentos);
        assertTrue(m.resumen.bytesTotal > 0);

        try (Directory dir = FSDirectory.open(c.salida.resolve("p2_stemming"));
             DirectoryReader r = DirectoryReader.open(dir)) {
            // "Fossils" y "fossil" -> fossil (Porter2), en 2 documentos
            assertEquals(2, r.docFreq(new Term(IndexadorLucene.CAMPO_TEXTO, "fossil")));
            // genero protegido: no se le aplica la raiz
            assertEquals(1, r.docFreq(new Term(IndexadorLucene.CAMPO_TEXTO, "tyrannosaurus")));
            // los campos almacenados conservan id, url y titulo
            Document d = r.storedFields().document(0);
            assertTrue(d.get("url").startsWith("https://a.org/"));
            assertTrue(d.get("titulo").startsWith("Doc "));
            assertEquals(vocabulario(r).values().stream().mapToLong(Long::longValue).sum(), m.resumen.ocurrencias);
        }
    }

    @AfterAll
    static void cerrar() {
        ANALIZADORES.values().forEach(PaleoAnalyzer::close);
    }
}
