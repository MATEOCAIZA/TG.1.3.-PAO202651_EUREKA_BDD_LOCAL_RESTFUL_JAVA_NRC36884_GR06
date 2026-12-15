package ec.edu.monster.mashup;

import java.util.List;

/**
 * Lo que la parte mashup de un cliente Java necesita de su servidor (SOAP o REST). Cada cliente lo implementa
 * en su controlador con su forma de llamar; las pantallas (ConsolaMashup, VentanaMashup) solo usan esta interfaz.
 * Copia única en _MASHUP_COMUN/java.
 */
public final class Mashup {

    private Mashup() {
    }

    public interface Servicio {
        /** Tipo de servidor que se muestra en todas las pantallas: "SOAP · JAVA" o "REST · JAVA". */
        String nodo();

        List<Agencia> agencias() throws Exception;

        Comercio consultarQR(String contenido) throws Exception;

        /** importe como texto con punto decimal ("10.50"); clave: la misma en cada reintento del mismo pago. */
        Resultado pagar(String cuenta, String contenido, String importe, String clave) throws Exception;

        List<Pago> historial(String cuenta) throws Exception;

        Resultado reversar(String referencia, String usuario, String clave) throws Exception;

        List<Comercio> comercios() throws Exception;

        Comercio registrarComercio(String nombre, String ruc, String cuenta) throws Exception;

        /** Saldo de la cuenta; lanza Exception si no existe. */
        double saldo(String cuenta) throws Exception;

        /** USD o PEN; vacío si la cuenta no existe. */
        String moneda(String cuenta) throws Exception;
    }

    /** Color propio de cada tipo de servidor, para no confundirlos con varios clientes abiertos. */
    public static int color(String nodo) {
        boolean soap = nodo.startsWith("SOAP");
        if (nodo.endsWith("JAVA")) return soap ? 0xF2C230 : 0x71D8E7; // amarillo / turquesa
        return soap ? 0xFF9F5A : 0xC79BFF;                            // naranja / violeta
    }

    public static final class Agencia {
        public String codigo, nombre, direccion, ciudad, telefono, horario, servicios;
        public double latitud, longitud;

        public Agencia(String codigo, String nombre, String direccion, String ciudad, String telefono,
                String horario, String servicios, double latitud, double longitud) {
            this.codigo = codigo; this.nombre = nombre; this.direccion = direccion; this.ciudad = ciudad;
            this.telefono = telefono; this.horario = horario; this.servicios = servicios;
            this.latitud = latitud; this.longitud = longitud;
        }

        /** JSON para mapa.html (cargarAgencias / ?datos=). */
        public String json() {
            return String.format(java.util.Locale.ROOT,
                    "{\"codigo\":%s,\"nombre\":%s,\"direccion\":%s,\"ciudad\":%s,\"telefono\":%s,\"horario\":%s,\"latitud\":%.7f,\"longitud\":%.7f}",
                    q(codigo), q(nombre), q(direccion), q(ciudad), q(telefono), q(horario), latitud, longitud);
        }
    }

    public static final class Comercio {
        public boolean exito;
        public String mensaje, nombre, ruc, cuenta, contenidoQr;

        public Comercio(boolean exito, String mensaje, String nombre, String ruc, String cuenta, String contenidoQr) {
            this.exito = exito; this.mensaje = mensaje; this.nombre = nombre; this.ruc = ruc;
            this.cuenta = cuenta; this.contenidoQr = contenidoQr;
        }
    }

    public static final class Resultado {
        public boolean exito;
        public String mensaje, referencia;
        public double saldo;

        public Resultado(boolean exito, String mensaje, String referencia, double saldo) {
            this.exito = exito; this.mensaje = mensaje; this.referencia = referencia; this.saldo = saldo;
        }
    }

    public static final class Pago {
        public String referencia, fecha, cuentaOrigen, comercio, estado;
        public double importe;

        public Pago(String referencia, String fecha, String cuentaOrigen, String comercio, double importe, String estado) {
            this.referencia = referencia; this.fecha = fecha; this.cuentaOrigen = cuentaOrigen;
            this.comercio = comercio; this.importe = importe; this.estado = estado;
        }
    }

    /** Lista de agencias como arreglo JSON. */
    public static String json(List<Agencia> agencias) {
        StringBuilder b = new StringBuilder("[");
        for (Agencia a : agencias) {
            if (b.length() > 1) b.append(',');
            b.append(a.json());
        }
        return b.append(']').toString();
    }

    private static String q(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
