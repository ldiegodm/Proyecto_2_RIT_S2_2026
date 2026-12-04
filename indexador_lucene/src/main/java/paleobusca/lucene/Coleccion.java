package paleobusca.lucene;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lee la coleccion del proyecto 1 igual que el indexador propio: los metadatos salen de la tabla
 * {@code documentos} de arana.db y el contenido de cada documento es su archivo .txt
 * ({@code ruta_archivo_txt}, relativa a la carpeta de datos). Se indexa solo el texto del .txt;
 * la primera linea del .txt ya es el titulo de la pagina.
 */
public final class Coleccion {

    /** Una fila de la tabla documentos. */
    public record Documento(int id, String url, String titulo, String rutaTxt) {}

    private final Path datos;
    private final Path baseDatos;

    public Coleccion(Path datos, String baseDatos) {
        this.datos = datos;
        this.baseDatos = datos.resolve(baseDatos);
    }

    public Path baseDatos() {
        return baseDatos;
    }

    /** Documentos en orden de id. La base se abre en modo solo lectura: el indexador nunca la modifica. */
    public List<Documento> documentos(int maxDocs) throws SQLException {
        if (!Files.isRegularFile(baseDatos)) {
            throw new IllegalArgumentException("No existe la base de datos " + baseDatos
                    + ". Revise [coleccion] datos en indexador.conf o use --datos.");
        }
        String url = "jdbc:sqlite:file:" + baseDatos.toAbsolutePath().toString().replace('\\', '/') + "?mode=ro";
        String sql = "SELECT id, url_original, titulo, ruta_archivo_txt FROM documentos ORDER BY id"
                + (maxDocs > 0 ? " LIMIT " + maxDocs : "");
        List<Documento> out = new ArrayList<>();
        try (Connection con = DriverManager.getConnection(url);
             PreparedStatement st = con.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                out.add(new Documento(rs.getInt(1), nulo(rs.getString(2)), nulo(rs.getString(3)), nulo(rs.getString(4))));
            }
        }
        return out;
    }

    /**
     * Texto del documento, o null si el archivo no existe. Se decodifica como UTF-8 reemplazando los
     * bytes invalidos por U+FFFD, igual que Python con errors="replace" (U+FFFD es un separador para
     * el tokenizador, asi que no cambia los terminos). Los fines de linea \r\n y \r se convierten en
     * \n, como hace Python al abrir un archivo en modo texto; asi el paso "unir guiones de fin de
     * linea" ve lo mismo en los dos indexadores.
     */
    public String texto(Documento d) throws IOException {
        if (d.rutaTxt().isEmpty()) return null;
        String s;
        try {
            s = new String(Files.readAllBytes(datos.resolve(d.rutaTxt())), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return null;
        }
        return s.indexOf('\r') < 0 ? s : s.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }
}
