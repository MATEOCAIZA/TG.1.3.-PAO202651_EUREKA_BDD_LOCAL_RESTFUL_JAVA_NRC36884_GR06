package ec.edu.monster.mashup;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Mashup.Servicio sobre la API REST de WS_EurekaBank (clientes REST Java, incluido Android).
 * base: http://host:8080/WS_EurekaBank/webresources. Copia única en _MASHUP_COMUN/java-rest.
 */
public class ServicioMashupRest implements Mashup.Servicio {

    private static final String FORM = "application/x-www-form-urlencoded";
    private final String base;

    public ServicioMashupRest(String base) {
        this.base = base;
    }

    private Object pedir(String metodo, String ruta, String cuerpo, int... aceptados) throws IOException {
        MashupApis.Respuesta r = MashupApis.http(metodo, base + ruta, cuerpo, FORM);
        if (r.codigo >= 500 || r.cuerpo.isEmpty()) throw new IOException("El servidor respondió HTTP " + r.codigo);
        return MashupApis.json(r.cuerpo);
    }

    private static String s(Map<?, ?> m, String k) { Object v = m.get(k); return v == null ? "" : v.toString(); }
    private static double d(Map<?, ?> m, String k) { Object v = m.get(k); return v instanceof Number ? ((Number) v).doubleValue() : 0; }
    private static boolean b(Map<?, ?> m, String k) { return Boolean.TRUE.equals(m.get(k)); }
    private static String u(String v) throws IOException { return URLEncoder.encode(v == null ? "" : v, "UTF-8"); }

    private static Mashup.Comercio comercio(Object o) {
        Map<?, ?> m = (Map<?, ?>) o;
        return new Mashup.Comercio(b(m, "exito"), s(m, "mensaje"), s(m, "nombre"), s(m, "ruc"), s(m, "cuentaReceptora"), s(m, "contenidoQr"));
    }

    private static Mashup.Resultado resultado(Object o) {
        Map<?, ?> m = (Map<?, ?>) o;
        return new Mashup.Resultado(b(m, "exito"), s(m, "mensaje"), s(m, "referencia"), d(m, "saldo"));
    }

    public String nodo() {
        return "REST · JAVA";
    }

    public List<Mashup.Agencia> agencias() throws IOException {
        List<Mashup.Agencia> l = new ArrayList<>();
        for (Object o : (List<?>) pedir("GET", "/mashup/agencias", null)) {
            Map<?, ?> m = (Map<?, ?>) o;
            l.add(new Mashup.Agencia(s(m, "codigo"), s(m, "nombre"), s(m, "direccion"), s(m, "ciudad"), s(m, "telefono"),
                    s(m, "horario"), s(m, "servicios"), d(m, "latitud"), d(m, "longitud")));
        }
        return l;
    }

    public Mashup.Comercio consultarQR(String contenido) throws IOException {
        return comercio(pedir("GET", "/mashup/qr?contenido=" + u(contenido), null));
    }

    public Mashup.Resultado pagar(String cuenta, String contenido, String importe, String clave) throws IOException {
        return resultado(pedir("POST", "/mashup/pagos", MashupApis.formulario("cuentaOrigen", cuenta, "contenido", contenido,
                "importe", importe, "claveIdempotencia", clave)));
    }

    public List<Mashup.Pago> historial(String cuenta) throws IOException {
        List<Mashup.Pago> l = new ArrayList<>();
        for (Object o : (List<?>) pedir("GET", "/mashup/pagos/" + u(cuenta), null)) {
            Map<?, ?> m = (Map<?, ?>) o;
            l.add(new Mashup.Pago(s(m, "referencia"), s(m, "fecha"), s(m, "cuentaOrigen"), s(m, "comercio"), d(m, "importe"), s(m, "estado")));
        }
        return l;
    }

    public Mashup.Resultado reversar(String referencia, String usuario, String clave) throws IOException {
        return resultado(pedir("POST", "/mashup/pagos/" + u(referencia) + "/reverso", MashupApis.formulario("usuario", usuario, "clave", clave)));
    }

    public List<Mashup.Comercio> comercios() throws IOException {
        List<Mashup.Comercio> l = new ArrayList<>();
        for (Object o : (List<?>) pedir("GET", "/mashup/comercios", null)) l.add(comercio(o));
        return l;
    }

    public Mashup.Comercio registrarComercio(String nombre, String ruc, String cuenta) throws IOException {
        return comercio(pedir("POST", "/mashup/comercios", MashupApis.formulario("nombre", nombre, "ruc", ruc, "cuentaReceptora", cuenta)));
    }

    public double saldo(String cuenta) throws IOException {
        Object o = pedir("GET", "/coreBancario/saldo/" + u(cuenta), null);
        Object v = ((Map<?, ?>) o).get("saldo");
        if (!(v instanceof Number) || ((Number) v).doubleValue() < 0) throw new IOException("La cuenta no existe o no está activa.");
        return ((Number) v).doubleValue();
    }

    public String moneda(String cuenta) throws IOException {
        return s((Map<?, ?>) pedir("GET", "/mashup/moneda/" + u(cuenta), null), "moneda");
    }
}
