package ec.edu.monster.servicio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tasa de cambio (Frankfurter, BCE) para pagos QR y transferencias entre soles y dólares. La consulta el servidor, nunca
 * el cliente, para que nadie pueda alterarla. Este archivo es idéntico en WS_EUREKA (SOAP) y WS_EurekaBank (REST).
 */
final class Tasas {

    private static final String API = "https://api.frankfurter.dev/v2/rate/";
    private static final Pattern VALOR = Pattern.compile("\"rate\"\\s*:\\s*([0-9.]+(?:[eE][-+]?\\d+)?)");
    private static final long VIGENCIA_MS = 10 * 60 * 1000L;
    private static final Map<String, Object[]> CACHE = new ConcurrentHashMap<>();

    private Tasas() {
    }

    /** Código internacional de Cuenta.chr_monecodigo; vacío si no se admite. */
    static String iso(String codigo) {
        return "02".equals(codigo) ? "USD" : "01".equals(codigo) ? "PEN" : "";
    }

    /** Cuánto vale 1 unidad de origen en destino. Sin una tasa de hace 10 minutos o menos falla: con dinero no se usa una vieja. */
    static BigDecimal obtener(String origen, String destino) throws IOException {
        String par = origen + "/" + destino;
        Object[] previa = CACHE.get(par);
        if (previa != null && System.currentTimeMillis() - (Long) previa[1] < VIGENCIA_MS) {
            return (BigDecimal) previa[0];
        }
        HttpURLConnection c = (HttpURLConnection) new URL(API + par).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setRequestProperty("User-Agent", "EurekaBank-Mashup/1.0 (proyecto academico)");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] trozo = new byte[1024];
            for (int n; (n = in.read(trozo)) > 0;) {
                b.write(trozo, 0, n);
            }
            Matcher m = VALOR.matcher(b.toString("UTF-8"));
            if (!m.find() || new BigDecimal(m.group(1)).signum() <= 0) {
                throw new IOException("Respuesta sin tasa para " + par);
            }
            BigDecimal tasa = new BigDecimal(m.group(1));
            CACHE.put(par, new Object[]{tasa, System.currentTimeMillis()});
            return tasa;
        } finally {
            c.disconnect();
        }
    }

    static BigDecimal convertir(BigDecimal importe, BigDecimal tasa) {
        return importe.multiply(tasa).setScale(2, RoundingMode.HALF_UP);
    }

    /** Moneda de la cuenta, o vacío si no existe. */
    static String moneda(Connection cn, String cuenta) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("SELECT chr_monecodigo FROM Cuenta WHERE chr_cuencodigo = ?")) {
            ps.setString(1, cuenta);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? iso(rs.getString(1)) : "";
            }
        }
    }

    /** Deja en auditoria el cambio de divisa de una transferencia, dentro de su misma transacción. */
    static void registrar(Connection cn, String empleado, String origen, String destino, double enviado, double recibido)
            throws SQLException {
        String de = moneda(cn, origen), a = moneda(cn, destino);
        if (de.equals(a)) {
            return;
        }
        try (PreparedStatement ps = cn.prepareStatement(
                "INSERT INTO auditoria (usuario, accion, detalle) VALUES (?, 'CAMBIO_DIVISA', ?)")) {
            ps.setString(1, empleado);
            ps.setString(2, String.format(java.util.Locale.ROOT, "Transferencia %s a %s: %.2f %s = %.2f %s",
                    origen, destino, enviado, de, recibido, a));
            ps.executeUpdate();
        }
    }

    /** Lo que recibe la cuenta destino al transferir un importe en la moneda de la cuenta origen. */
    static double entreCuentas(Connection cn, String origen, String destino, double importe) throws SQLException {
        String de = moneda(cn, origen), a = moneda(cn, destino);
        if (de.isEmpty() || a.isEmpty() || de.equals(a)) {
            return importe; // si una cuenta no existe, lo rechaza la propia transferencia
        }
        try {
            BigDecimal recibido = convertir(BigDecimal.valueOf(importe), obtener(de, a));
            if (recibido.signum() <= 0) {
                throw new SQLException("ERROR, el importe es demasiado pequeño para convertirlo a " + a + ".");
            }
            return recibido.doubleValue();
        } catch (IOException e) {
            throw new SQLException("ERROR, no se pudo consultar la tasa de cambio. No se movió dinero.", e);
        }
    }
}
