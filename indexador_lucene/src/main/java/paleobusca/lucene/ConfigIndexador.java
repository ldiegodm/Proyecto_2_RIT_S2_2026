package paleobusca.lucene;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Configuracion del indexador de Lucene, leida de un archivo INI de Linux (indexador.conf).
 * Usa las mismas reglas que los perfiles de normalizacion (ConfigNormalizacion / paleonorm/config.py):
 * secciones [x], "clave = valor", comentarios con # o ; en su propia linea, booleanos si/no y rutas
 * relativas a la carpeta del archivo.
 */
public final class ConfigIndexador {

    public Path datos;
    public String baseDatos = "arana.db";
    public int maxDocs = 0;

    public List<Path> perfiles = new ArrayList<>();
    public Path salida;
    public int hilos = 0;
    public double ramBufferMb = 256;
    public boolean posiciones = false;
    public boolean fusionarSegmentos = true;
    public boolean archivoCompuesto = false;
    public boolean compresionMaxima = true;
    public boolean similitudClasica = true;

    public String equipo = "";
    public List<String> muestra = new ArrayList<>();

    public static ConfigIndexador desdeArchivo(Path conf) throws IOException {
        return desdeArchivo(conf, List.of());
    }

    /**
     * Lee el archivo y luego aplica cambios "seccion.clave=valor" (opcion --set de la linea de
     * comandos), con las mismas validaciones que si estuvieran escritos en el archivo.
     */
    public static ConfigIndexador desdeArchivo(Path conf, List<String> cambios) throws IOException {
        Map<String, Map<String, String>> ini = leerIni(conf);
        for (String cambio : cambios) {
            int punto = cambio.indexOf('.'), igual = cambio.indexOf('=');
            if (punto < 0 || igual < punto) {
                throw new IllegalArgumentException("--set espera seccion.clave=valor, no: " + cambio);
            }
            ini.computeIfAbsent(cambio.substring(0, punto).strip(), k -> new LinkedHashMap<>())
                    .put(cambio.substring(punto + 1, igual).strip().toLowerCase(Locale.ROOT), cambio.substring(igual + 1).strip());
        }
        Path base = conf.toAbsolutePath().getParent();
        Map<String, String> col = ini.getOrDefault("coleccion", Map.of());
        Map<String, String> idx = ini.getOrDefault("indexador", Map.of());
        Map<String, String> med = ini.getOrDefault("medicion", Map.of());

        ConfigIndexador c = new ConfigIndexador();
        c.datos = base.resolve(texto(col, "datos", "../datos")).normalize();
        c.baseDatos = texto(col, "base_datos", c.baseDatos);
        c.maxDocs = Integer.parseInt(texto(col, "max_docs", "0"));

        for (String p : lista(texto(idx, "perfiles", ""))) c.perfiles.add(base.resolve(p).normalize());
        c.salida = base.resolve(texto(idx, "salida", "../indices/lucene")).normalize();
        c.hilos = Integer.parseInt(texto(idx, "hilos", "0"));
        c.ramBufferMb = Double.parseDouble(texto(idx, "ram_buffer_mb", "256"));
        c.posiciones = opcion(conf, idx, "ocurrencias", "frecuencias", "posiciones", "frecuencias");
        c.fusionarSegmentos = booleano(conf, idx, "fusionar_segmentos", true);
        c.archivoCompuesto = booleano(conf, idx, "archivo_compuesto", false);
        c.compresionMaxima = opcion(conf, idx, "compresion_almacenados", "velocidad", "compresion", "compresion");
        c.similitudClasica = opcion(conf, idx, "similitud", "bm25", "clasica", "clasica");

        c.equipo = texto(med, "equipo", "");
        c.muestra = lista(texto(med, "muestra", ""));
        return c;
    }

    public int hilosEfectivos() {
        return hilos > 0 ? hilos : Runtime.getRuntime().availableProcessors();
    }

    // ------------------------------------------------------------------ INI

    static Map<String, Map<String, String>> leerIni(Path ruta) throws IOException {
        Map<String, Map<String, String>> ini = new LinkedHashMap<>();
        Map<String, String> actual = null;
        int n = 0;
        for (String linea : Files.readAllLines(ruta, StandardCharsets.UTF_8)) {
            n++;
            String l = linea.strip();
            if (l.isEmpty() || l.startsWith("#") || l.startsWith(";")) continue;
            if (l.startsWith("[") && l.endsWith("]")) {
                actual = ini.computeIfAbsent(l.substring(1, l.length() - 1).strip(), k -> new LinkedHashMap<>());
                continue;
            }
            int corte = l.indexOf('=');
            if (actual == null || corte < 0) {
                throw new IllegalArgumentException(ruta + ":" + n + ": linea no valida: " + linea);
            }
            actual.put(l.substring(0, corte).strip().toLowerCase(Locale.ROOT), l.substring(corte + 1).strip());
        }
        return ini;
    }

    static List<String> lista(String valor) {
        List<String> out = new ArrayList<>();
        for (String s : valor.split(",")) if (!s.isBlank()) out.add(s.strip());
        return out;
    }

    private static String texto(Map<String, String> s, String clave, String defecto) {
        String v = s.get(clave);
        return v == null || v.isEmpty() ? defecto : v;
    }

    private static boolean booleano(Path conf, Map<String, String> s, String clave, boolean defecto) {
        return opcion(conf, s, clave, "no", "si", defecto ? "si" : "no");
    }

    /** Devuelve true si el valor es {@code siTrue}, false si es {@code siFalse}; cualquier otro es error. */
    private static boolean opcion(Path conf, Map<String, String> s, String clave, String siFalse, String siTrue, String defecto) {
        String v = texto(s, clave, defecto).toLowerCase(Locale.ROOT);
        if (!v.equals(siFalse) && !v.equals(siTrue)) {
            throw new IllegalArgumentException(conf + ": " + clave + " debe ser '" + siFalse + "' o '" + siTrue + "', no '" + v + "'");
        }
        return v.equals(siTrue);
    }
}
