package ec.edu.monster.mashup;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * APIs externas del mashup para los clientes Java (consola, Swing y Android): tasas de Frankfurter, rutas de OSRM,
 * distancia y lectura de importes. Sin dependencias, para compilar igual en JDK 8 y en Android.
 * Copia única en _MASHUP_COMUN/java; cada cliente lleva una copia en su paquete ec.edu.monster.mashup.
 * En Android debe llamarse fuera del hilo principal.
 */
public final class MashupApis {

    public static final String[] MONEDAS = {"EUR", "PEN", "COP", "MXN", "GBP", "JPY"};
    /** Para convertir un monto: las tres primeras letras son el código. */
    public static final String[] DIVISAS = {"USD · Dólar", "EUR · Euro", "PEN · Sol peruano", "COP · Peso colombiano",
        "MXN · Peso mexicano", "GBP · Libra esterlina", "JPY · Yen"};
    private static final String FRANKFURTER = "https://api.frankfurter.dev/v2/rate/";
    private static final String OSRM = "https://router.project-osrm.org/route/v1/driving/";
    private static final String VALHALLA = "https://valhalla1.openstreetmap.de/route?json=";
    private static final long VIGENCIA_MS = 10 * 60 * 1000;
    private static final Map<String, Tasa> CACHE = new HashMap<>();

    private MashupApis() {
    }

    /** Tasa de cambio. deRespaldo indica que Frankfurter falló y se usa la última conocida. */
    public static final class Tasa {
        public final String origen, destino, fecha;
        public final double valor;
        public final boolean deRespaldo;
        final long obtenida;

        Tasa(String origen, String destino, double valor, String fecha, boolean deRespaldo, long obtenida) {
            this.origen = origen; this.destino = destino; this.valor = valor; this.fecha = fecha;
            this.deRespaldo = deRespaldo; this.obtenida = obtenida;
        }
    }

    /** Ruta en auto. exacta es false si OSRM no respondió y la distancia es en línea recta. */
    public static final class Ruta {
        public final double distanciaKm, minutos;
        public final List<String> pasos;
        public final boolean exacta;

        Ruta(double distanciaKm, double minutos, List<String> pasos, boolean exacta) {
            this.distanciaKm = distanciaKm; this.minutos = minutos; this.pasos = pasos; this.exacta = exacta;
        }
    }

    /** Cuánto vale 1 unidad de origen en destino. Caché de 10 minutos; si la API falla, la última tasa o IOException. */
    public static synchronized Tasa tasa(String origen, String destino) throws IOException {
        String clave = origen + "/" + destino;
        long ahora = System.currentTimeMillis();
        if (origen.equals(destino)) {
            return new Tasa(origen, destino, 1, "", false, ahora);
        }
        Tasa previa = CACHE.get(clave);
        if (previa != null && ahora - previa.obtenida < VIGENCIA_MS) {
            return previa;
        }
        try {
            Map<?, ?> r = (Map<?, ?>) json(get(FRANKFURTER + origen + "/" + destino));
            Tasa t = new Tasa(origen, destino, ((Number) r.get("rate")).doubleValue(), String.valueOf(r.get("date")), false, ahora);
            CACHE.put(clave, t);
            return t;
        } catch (IOException | RuntimeException e) {
            if (previa != null) {
                return new Tasa(origen, destino, previa.valor, previa.fecha, true, previa.obtenida);
            }
            throw new IOException("No se pudo obtener la tasa " + clave + " de Frankfurter", e);
        }
    }

    /** Código de una moneda escrita por el usuario o elegida de DIVISAS ("eur", "EUR · Euro"). */
    private static String divisa(String texto) {
        String t = texto == null ? "" : texto.trim().toUpperCase(Locale.ROOT);
        for (String d : DIVISAS) {
            if (t.equals(d.substring(0, 3)) || t.equals(d.toUpperCase(Locale.ROOT))) return d.substring(0, 3);
        }
        throw new IllegalArgumentException("Moneda no disponible. Use USD, EUR, PEN, COP, MXN, GBP o JPY.");
    }

    /** Convierte un monto sin cuenta: "50.00 USD = 46.51 EUR" y, en la segunda línea, la tasa con su fecha. */
    public static String convertir(Locale formato, String monto, String origen, String destino) throws IOException {
        double m = leerImporte(monto);
        String o = divisa(origen), d = divisa(destino);
        Tasa t = tasa(o, d);
        return String.format(formato, "%,.2f %s = %,.2f %s", m, o, m * t.valor, d)
                + String.format(Locale.ROOT, t.valor < 0.01 ? "\n1 %s = %.8f %s" : "\n1 %s = %.5f %s", o, t.valor, d)
                + (t.fecha.isEmpty() ? "" : "  (" + t.fecha + ")") + (t.deRespaldo ? "  última tasa conocida" : "");
    }

    /**
     * Rutas en auto por tipo, en este orden: "Más rápida", "Normal" y "Más corta". Valhalla calcula la normal (la
     * recomendada), sus alternativas y la más corta; la más rápida es la de menor tiempo de todas. Si no responde queda
     * OSRM, que solo da la más rápida. No se devuelve un tipo que no se pudo calcular.
     */
    public static Map<String, Ruta> rutas(double lat1, double lon1, double lat2, double lon2) {
        Map<String, Ruta> r = new LinkedHashMap<>();
        List<Ruta> todas;
        try {
            todas = valhalla(lat1, lon1, lat2, lon2, false);
        } catch (IOException | RuntimeException e) {
            r.put("Más rápida", ruta(lat1, lon1, lat2, lon2));
            return r;
        }
        Ruta normal = todas.get(0);
        boolean hayCorta = true;
        try {
            todas.addAll(valhalla(lat1, lon1, lat2, lon2, true));
        } catch (IOException | RuntimeException e) {
            hayCorta = false;
        }
        Ruta rapida = normal, corta = normal;
        for (Ruta x : todas) {
            if (x.minutos < rapida.minutos) rapida = x;
            if (x.distanciaKm < corta.distanciaKm) corta = x;
        }
        r.put("Más rápida", rapida);
        r.put("Normal", normal);
        if (hayCorta) r.put("Más corta", corta);
        return r;
    }

    private static List<Ruta> valhalla(double lat1, double lon1, double lat2, double lon2, boolean corta) throws IOException {
        String pedido = String.format(Locale.ROOT, "{\"locations\":[{\"lat\":%.6f,\"lon\":%.6f},{\"lat\":%.6f,\"lon\":%.6f}],"
                + "\"costing\":\"auto\",\"language\":\"es-ES\",\"units\":\"kilometers\",%s}", lat1, lon1, lat2, lon2,
                corta ? "\"costing_options\":{\"auto\":{\"shortest\":true}}" : "\"alternates\":2");
        Map<?, ?> d = (Map<?, ?>) json(get(VALHALLA + java.net.URLEncoder.encode(pedido, "UTF-8")));
        List<Ruta> l = new ArrayList<>();
        l.add(viaje((Map<?, ?>) d.get("trip")));
        if (d.get("alternates") != null) {
            for (Object a : (List<?>) d.get("alternates")) l.add(viaje((Map<?, ?>) ((Map<?, ?>) a).get("trip")));
        }
        return l;
    }

    private static Ruta viaje(Map<?, ?> v) {
        Map<?, ?> total = (Map<?, ?>) v.get("summary");
        List<String> pasos = new ArrayList<>();
        for (Object o : (List<?>) ((Map<?, ?>) ((List<?>) v.get("legs")).get(0)).get("maneuvers")) {
            Map<?, ?> m = (Map<?, ?>) o;
            double km = ((Number) m.get("length")).doubleValue();
            String dist = km >= 1 ? String.format(Locale.ROOT, " (%.1f km)", km) : km > 0 ? " (" + Math.round(km * 1000) + " m)" : "";
            pasos.add(str(m.get("instruction")).replaceAll("\\.$", "") + dist);
        }
        return new Ruta(((Number) total.get("length")).doubleValue(), ((Number) total.get("time")).doubleValue() / 60, pasos, true);
    }

    /** Ruta de OSRM con indicaciones en español; si OSRM falla, distancia en línea recta y sin pasos. */
    public static Ruta ruta(double lat1, double lon1, double lat2, double lon2) {
        try {
            String url = String.format(Locale.ROOT, "%s%.6f,%.6f;%.6f,%.6f?overview=false&steps=true", OSRM, lon1, lat1, lon2, lat2);
            Map<?, ?> r = (Map<?, ?>) json(get(url));
            if (!"Ok".equals(r.get("code"))) {
                throw new IOException(String.valueOf(r.get("code")));
            }
            Map<?, ?> ruta = (Map<?, ?>) ((List<?>) r.get("routes")).get(0);
            List<String> pasos = new ArrayList<>();
            for (Object l : (List<?>) ruta.get("legs")) {
                for (Object s : (List<?>) ((Map<?, ?>) l).get("steps")) {
                    Map<?, ?> paso = (Map<?, ?>) s;
                    Map<?, ?> m = (Map<?, ?>) paso.get("maneuver");
                    pasos.add(paso(str(m.get("type")), str(m.get("modifier")), str(paso.get("name")),
                            ((Number) paso.get("distance")).doubleValue()));
                }
            }
            return new Ruta(((Number) ruta.get("distance")).doubleValue() / 1000,
                    ((Number) ruta.get("duration")).doubleValue() / 60, pasos, true);
        } catch (IOException | RuntimeException e) {
            return new Ruta(haversineKm(lat1, lon1, lat2, lon2), 0, new ArrayList<String>(), false);
        }
    }

    /** Indicación en español a partir de la maniobra de OSRM. */
    public static String paso(String tipo, String giro, String via, double metros) {
        String g;
        switch (giro) {
            case "left": g = "a la izquierda"; break;
            case "right": g = "a la derecha"; break;
            case "slight left": g = "ligeramente a la izquierda"; break;
            case "slight right": g = "ligeramente a la derecha"; break;
            case "sharp left": g = "cerrado a la izquierda"; break;
            case "sharp right": g = "cerrado a la derecha"; break;
            case "straight": g = "recto"; break;
            case "uturn": g = "en U"; break;
            default: g = "";
        }
        String por = via.isEmpty() ? "" : " por " + via;
        String t;
        switch (tipo) {
            case "depart": t = "Salga" + por; break;
            case "arrive": return "Llegó a la agencia";
            case "turn": case "end of road": t = "Gire " + g + por; break;
            case "roundabout": case "rotary": t = "En el redondel, tome la salida indicada" + por; break;
            case "fork": t = "En la bifurcación, manténgase " + g + por; break;
            case "merge": t = "Incorpórese" + por; break;
            default: t = "Continúe " + g + por;
        }
        String dist = metros >= 1000 ? String.format(Locale.ROOT, "%.1f km", metros / 1000) : Math.round(metros) + " m";
        return t.replaceAll("\\s+", " ").trim() + " (" + dist + ")";
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = Math.PI / 180, x = Math.sin((lat2 - lat1) * r / 2), y = Math.sin((lon2 - lon1) * r / 2);
        return 12742 * Math.asin(Math.sqrt(x * x + Math.cos(lat1 * r) * Math.cos(lat2 * r) * y * y));
    }

    /**
     * Importe escrito por el usuario: acepta coma o punto decimal (esta PC está en es-ES), mayor que 0 y con
     * 2 decimales como máximo. Rechaza separadores de miles ("1.234,5") para no adivinar.
     */
    public static double leerImporte(String texto) {
        String t = texto == null ? "" : texto.trim().replace(',', '.');
        if (!t.matches("\\d+(\\.\\d{1,2})?")) {
            throw new IllegalArgumentException("Importe inválido: use números con hasta 2 decimales (ej. 10,50).");
        }
        BigDecimal v = new BigDecimal(t);
        if (v.signum() <= 0) {
            throw new IllegalArgumentException("El importe debe ser mayor que cero.");
        }
        return v.doubleValue();
    }

    /** Clave para que un reintento del mismo pago no cobre dos veces. */
    public static String nuevaClave() {
        return java.util.UUID.randomUUID().toString();
    }

    public static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "EurekaBank-Mashup/1.0 (proyecto academico)");
        c.setRequestProperty("Accept", "application/json");
        try {
            int codigo = c.getResponseCode();
            InputStream in = codigo < 400 ? c.getInputStream() : c.getErrorStream();
            String cuerpo = leer(in);
            if (codigo >= 400) {
                throw new IOException("HTTP " + codigo + " en " + url);
            }
            return cuerpo;
        } finally {
            c.disconnect();
        }
    }

    /** Respuesta HTTP con su código: los servidores REST devuelven 400/404 con un JSON que explica el rechazo. */
    public static final class Respuesta {
        public final int codigo;
        public final String cuerpo;

        Respuesta(int codigo, String cuerpo) {
            this.codigo = codigo; this.cuerpo = cuerpo;
        }
    }

    /** Petición a un servidor propio. tipo: "application/x-www-form-urlencoded" o "application/json"; cuerpo puede ser null. */
    public static Respuesta http(String metodo, String url, String cuerpo, String tipo) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setRequestMethod(metodo);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (cuerpo != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", tipo + "; charset=UTF-8");
                c.getOutputStream().write(cuerpo.getBytes(StandardCharsets.UTF_8));
            }
            int codigo = c.getResponseCode();
            return new Respuesta(codigo, leer(codigo < 400 ? c.getInputStream() : c.getErrorStream()));
        } finally {
            c.disconnect();
        }
    }

    /** Formulario application/x-www-form-urlencoded a partir de pares nombre, valor. */
    public static String formulario(String... pares) {
        StringBuilder b = new StringBuilder();
        try {
            for (int i = 0; i < pares.length; i += 2) {
                if (b.length() > 0) b.append('&');
                b.append(java.net.URLEncoder.encode(pares[i], "UTF-8")).append('=')
                        .append(java.net.URLEncoder.encode(pares[i + 1] == null ? "" : pares[i + 1], "UTF-8"));
            }
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        return b.toString();
    }

    static String leer(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) {
            b.write(buf, 0, n);
        }
        in.close();
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    // ── JSON mínimo: objetos → Map, arreglos → List, números → Double, true/false, null, texto ─────────
    public static Object json(String texto) {
        int[] i = {0};
        Object v = valor(texto, i);
        espacios(texto, i);
        if (i[0] != texto.length()) {
            throw new IllegalArgumentException("JSON inválido en la posición " + i[0]);
        }
        return v;
    }

    private static void espacios(String s, int[] i) {
        while (i[0] < s.length() && Character.isWhitespace(s.charAt(i[0]))) i[0]++;
    }

    private static Object valor(String s, int[] i) {
        espacios(s, i);
        if (i[0] >= s.length()) throw new IllegalArgumentException("JSON incompleto");
        char c = s.charAt(i[0]);
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>();
            i[0]++;
            espacios(s, i);
            if (s.charAt(i[0]) == '}') { i[0]++; return m; }
            while (true) {
                espacios(s, i);
                String k = cadena(s, i);
                espacios(s, i);
                if (s.charAt(i[0]++) != ':') throw new IllegalArgumentException("Se esperaba ':'");
                m.put(k, valor(s, i));
                espacios(s, i);
                char sep = s.charAt(i[0]++);
                if (sep == '}') return m;
                if (sep != ',') throw new IllegalArgumentException("Se esperaba ',' o '}'");
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>();
            i[0]++;
            espacios(s, i);
            if (s.charAt(i[0]) == ']') { i[0]++; return l; }
            while (true) {
                l.add(valor(s, i));
                espacios(s, i);
                char sep = s.charAt(i[0]++);
                if (sep == ']') return l;
                if (sep != ',') throw new IllegalArgumentException("Se esperaba ',' o ']'");
            }
        }
        if (c == '"') return cadena(s, i);
        if (s.startsWith("true", i[0])) { i[0] += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i[0])) { i[0] += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i[0])) { i[0] += 4; return null; }
        int ini = i[0];
        while (i[0] < s.length() && "+-0123456789.eE".indexOf(s.charAt(i[0])) >= 0) i[0]++;
        if (ini == i[0]) throw new IllegalArgumentException("Valor JSON inesperado en la posición " + ini);
        return Double.valueOf(s.substring(ini, i[0]));
    }

    private static String cadena(String s, int[] i) {
        if (s.charAt(i[0]++) != '"') throw new IllegalArgumentException("Se esperaba texto");
        StringBuilder b = new StringBuilder();
        while (true) {
            char c = s.charAt(i[0]++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            char e = s.charAt(i[0]++);
            switch (e) {
                case 'n': b.append('\n'); break;
                case 't': b.append('\t'); break;
                case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'u': b.append((char) Integer.parseInt(s.substring(i[0], i[0] + 4), 16)); i[0] += 4; break;
                default: b.append(e);
            }
        }
    }
}
