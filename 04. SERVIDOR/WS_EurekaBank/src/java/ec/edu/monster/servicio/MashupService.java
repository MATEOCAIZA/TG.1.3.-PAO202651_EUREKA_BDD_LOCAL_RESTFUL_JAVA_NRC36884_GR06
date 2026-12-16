package ec.edu.monster.servicio;

import ec.edu.monster.db.AccesoDB;
import ec.edu.monster.modelo.Agencia;
import ec.edu.monster.modelo.Comercio;
import ec.edu.monster.modelo.Pago;
import ec.edu.monster.modelo.ResultadoPago;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Datos del mashup (agencias, comercios, pagos QR) sobre las tablas de EurekaBankMashup/db/01-taller.sql.
 * Sigue las mismas reglas que el mashup web (PagoService): tipos 011-014, cobro en USD, idempotencia y estados
 * COMPLETADO/REVERSADO, porque REST Java comparte la base con él. Además acepta pagar desde una cuenta en soles:
 * el comercio cobra en dólares y a la cuenta se le descuenta lo equivalente (Tasas, tabla conversiones_pago).
 * Este archivo es idéntico en WS_EUREKA (SOAP) y WS_EurekaBank (REST).
 */
public class MashupService {

    public static final String PREFIJO = "EUREKABANK|PAY|";
    private static final String EMPLEADO = "0001"; // el mismo que usan las operaciones existentes
    private static final String DOLARES = "02";
    private static final BigDecimal MAXIMO = new BigDecimal("10000");
    private static final Pattern TOKEN = Pattern.compile("[0-9a-fA-F-]{36}");
    private static final Pattern RUC = Pattern.compile("\\d{13}");

    private final String canal;

    /** @param canal quién registra la operación en auditoría (por ejemplo WS_SOAP_JAVA) */
    public MashupService(String canal) {
        this.canal = canal;
    }

    /** Error de negocio: su mensaje se muestra tal cual al usuario. */
    static class Rechazo extends Exception {
        Rechazo(String mensaje) { super(mensaje); }
    }

    public static String token(String contenido) {
        String t = contenido == null ? "" : contenido.trim();
        if (t.toUpperCase().startsWith(PREFIJO)) {
            t = t.substring(PREFIJO.length());
        }
        return TOKEN.matcher(t).matches() ? t.toLowerCase() : null;
    }

    /** Importe en dólares: mayor que 0, hasta 10000 y con 2 decimales como máximo. */
    public static BigDecimal importe(String texto) throws Rechazo {
        try {
            BigDecimal v = new BigDecimal(texto.trim());
            if (v.signum() <= 0 || v.compareTo(MAXIMO) > 0 || v.stripTrailingZeros().scale() > 2) {
                throw new Rechazo("El importe debe ser mayor a 0, hasta 10000 y con 2 decimales.");
            }
            return v.setScale(2);
        } catch (NumberFormatException | NullPointerException e) {
            throw new Rechazo("El importe no es un número válido.");
        }
    }

    public List<Agencia> listarAgencias() throws SQLException {
        List<Agencia> lista = new ArrayList<>();
        try (Connection cn = AccesoDB.getConnection();
                PreparedStatement ps = cn.prepareStatement("SELECT codigo, nombre, direccion, ciudad, telefono, horario, "
                        + "servicios, latitud, longitud FROM agencias WHERE estado = 'ACTIVA' ORDER BY codigo");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lista.add(new Agencia(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        texto(rs.getString(5)), texto(rs.getString(6)), texto(rs.getString(7)),
                        rs.getDouble(8), rs.getDouble(9)));
            }
        }
        return lista;
    }

    private static final String COMERCIO_SQL = "SELECT e.id_establecimiento, e.nombre, e.ruc, e.id_cuenta_receptora, q.token "
            + "FROM establecimientos e JOIN codigos_qr q ON q.id_establecimiento = e.id_establecimiento ";

    private static Comercio comercio(ResultSet rs) throws SQLException {
        return new Comercio(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), PREFIJO + rs.getString(5));
    }

    public Comercio consultarQR(String contenido) throws SQLException {
        String token = token(contenido);
        if (token == null) {
            return Comercio.error("El código no es un QR de pago EurekaBank.");
        }
        try (Connection cn = AccesoDB.getConnection();
                PreparedStatement ps = cn.prepareStatement(COMERCIO_SQL + "WHERE q.token = ? AND q.estado = 'ACTIVO' "
                        + "AND e.estado = 'ACTIVO' AND (q.fecha_expiracion IS NULL OR q.fecha_expiracion > NOW())")) {
            ps.setString(1, token);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? comercio(rs) : Comercio.error("El código QR no existe o está inactivo.");
            }
        }
    }

    public List<Comercio> listarComercios() throws SQLException {
        List<Comercio> lista = new ArrayList<>();
        try (Connection cn = AccesoDB.getConnection();
                PreparedStatement ps = cn.prepareStatement(COMERCIO_SQL + "WHERE q.id_qr = (SELECT MIN(id_qr) FROM codigos_qr "
                        + "WHERE id_establecimiento = e.id_establecimiento AND estado = 'ACTIVO') ORDER BY e.nombre");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lista.add(comercio(rs));
            }
        }
        return lista;
    }

    public String monedaCuenta(String cuenta) throws SQLException {
        try (Connection cn = AccesoDB.getConnection()) {
            return Tasas.moneda(cn, cuenta);
        }
    }

    /** Datos de una cuenta bloqueada para la transacción en curso. */
    private static class Fila {
        String cliente, moneda, estado;
        BigDecimal saldo;
        int contador;
    }

    /** Bloquea las dos cuentas en una sola consulta ordenada, para no provocar interbloqueos. */
    private static Map<String, Fila> bloquear(Connection cn, String a, String b) throws SQLException {
        Map<String, Fila> filas = new HashMap<>();
        try (PreparedStatement ps = cn.prepareStatement("SELECT chr_cuencodigo, chr_cliecodigo, chr_monecodigo, "
                + "vch_cuenestado, dec_cuensaldo, int_cuencontmov FROM Cuenta WHERE chr_cuencodigo IN (?, ?) "
                + "ORDER BY chr_cuencodigo FOR UPDATE")) {
            ps.setString(1, a);
            ps.setString(2, b);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Fila f = new Fila();
                    f.cliente = rs.getString(2);
                    f.moneda = rs.getString(3);
                    f.estado = rs.getString(4);
                    f.saldo = rs.getBigDecimal(5);
                    f.contador = rs.getInt(6);
                    filas.put(rs.getString(1), f);
                }
            }
        }
        return filas;
    }

    /** Asienta un movimiento en la cuenta, como EurekaService.registrarTransferencia. */
    private static void asentar(Connection cn, String cuenta, Fila f, String tipo, BigDecimal importe, boolean salida,
            String otraCuenta) throws SQLException {
        f.saldo = salida ? f.saldo.subtract(importe) : f.saldo.add(importe);
        f.contador++;
        try (PreparedStatement ps = cn.prepareStatement(
                "UPDATE Cuenta SET dec_cuensaldo = ?, int_cuencontmov = ? WHERE chr_cuencodigo = ?")) {
            ps.setBigDecimal(1, f.saldo);
            ps.setInt(2, f.contador);
            ps.setString(3, cuenta);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = cn.prepareStatement("INSERT INTO Movimiento (chr_cuencodigo, int_movinumero, "
                + "dtt_movifecha, chr_emplcodigo, chr_tipocodigo, dec_moviimporte, chr_cuenreferencia) "
                + "VALUES (?, ?, SYSDATE(), ?, ?, ?, ?)")) {
            ps.setString(1, cuenta);
            ps.setInt(2, f.contador);
            ps.setString(3, EMPLEADO);
            ps.setString(4, tipo);
            ps.setBigDecimal(5, importe);
            ps.setString(6, otraCuenta);
            ps.executeUpdate();
        }
    }

    private void auditar(Connection cn, String usuario, String accion, String detalle) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement("INSERT INTO auditoria (usuario, accion, detalle) VALUES (?, ?, ?)")) {
            ps.setString(1, usuario);
            ps.setString(2, accion);
            ps.setString(3, detalle);
            ps.executeUpdate();
        }
    }

    /** Débito, crédito, pago, movimientos y auditoría se confirman juntos o nada. */
    public ResultadoPago pagarQR(String cuentaOrigen, String contenido, String importeTexto, String clave) throws SQLException {
        Connection cn = AccesoDB.getConnection();
        try {
            BigDecimal importe = importe(importeTexto);
            if (clave == null || clave.trim().length() < 8 || clave.length() > 64) {
                throw new Rechazo("Clave de operación inválida.");
            }
            String token = token(contenido);
            if (token == null) {
                throw new Rechazo("El código no es un QR de pago EurekaBank.");
            }
            // La tasa se consulta antes de bloquear las cuentas, para no retenerlas mientras responde internet
            String moneda = Tasas.moneda(cn, cuentaOrigen);
            BigDecimal tasa = null;
            if (!moneda.isEmpty() && !"USD".equals(moneda)) {
                try {
                    tasa = Tasas.obtener("USD", moneda);
                } catch (IOException sinTasa) {
                    // Se rechaza más abajo: antes hay que ver si este pago ya estaba registrado
                }
            }
            cn.setAutoCommit(false);
            long idQr, idEst;
            String receptora;
            try (PreparedStatement ps = cn.prepareStatement("SELECT q.id_qr, e.id_establecimiento, e.id_cuenta_receptora "
                    + "FROM codigos_qr q JOIN establecimientos e ON e.id_establecimiento = q.id_establecimiento "
                    + "WHERE q.token = ? AND q.estado = 'ACTIVO' AND e.estado = 'ACTIVO' "
                    + "AND (q.fecha_expiracion IS NULL OR q.fecha_expiracion > NOW())")) {
                ps.setString(1, token);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new Rechazo("El código QR no existe o está inactivo.");
                    }
                    idQr = rs.getLong(1);
                    idEst = rs.getLong(2);
                    receptora = rs.getString(3);
                }
            }
            if (receptora.equals(cuentaOrigen)) {
                throw new Rechazo("No puede pagar desde la cuenta receptora del comercio.");
            }
            Map<String, Fila> cuentas = bloquear(cn, cuentaOrigen, receptora);

            // Se consulta con las cuentas ya bloqueadas: un doble envío espera aquí y encuentra el pago
            try (PreparedStatement ps = cn.prepareStatement("SELECT referencia FROM pagos WHERE clave_idempotencia = ?")) {
                ps.setString(1, clave);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String ref = rs.getString(1);
                        Fila o = cuentas.get(cuentaOrigen);
                        cn.commit();
                        return new ResultadoPago(true, "El pago ya estaba registrado.", ref, o == null ? 0 : o.saldo.doubleValue());
                    }
                }
            }
            Fila origen = cuentas.get(cuentaOrigen), destino = cuentas.get(receptora);
            if (origen == null || !"ACTIVO".equals(origen.estado)) {
                throw new Rechazo("La cuenta de origen no existe o no está activa.");
            }
            if (destino == null || !"ACTIVO".equals(destino.estado)) {
                throw new Rechazo("La cuenta receptora del comercio no está disponible.");
            }
            if (moneda.isEmpty() || !DOLARES.equals(destino.moneda)) {
                throw new Rechazo("El comercio debe cobrar en una cuenta en dólares, y la de origen ser en dólares o soles.");
            }
            boolean convierte = !DOLARES.equals(origen.moneda);
            if (convierte && tasa == null) {
                throw new Rechazo("No se pudo consultar la tasa de cambio. No se cobró nada; intente de nuevo.");
            }
            BigDecimal descuento = convierte ? Tasas.convertir(importe, tasa) : importe;
            if (origen.saldo.compareTo(descuento) < 0) {
                throw new Rechazo("Saldo insuficiente." + (convierte ? " Se necesitan " + descuento + " " + moneda + "." : ""));
            }
            String referencia = "PAG-" + new SimpleDateFormat("yyyyMMdd").format(new Date()) + "-"
                    + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            asentar(cn, cuentaOrigen, origen, "011", descuento, true, receptora);
            asentar(cn, receptora, destino, "012", importe, false, cuentaOrigen);
            try (PreparedStatement ps = cn.prepareStatement("INSERT INTO pagos (referencia, id_cliente, id_cuenta_origen, "
                    + "id_establecimiento, id_qr, importe, moneda, estado, clave_idempotencia, fecha_pago) "
                    + "VALUES (?, ?, ?, ?, ?, ?, 'USD', 'COMPLETADO', ?, NOW())")) {
                ps.setString(1, referencia);
                ps.setString(2, origen.cliente);
                ps.setString(3, cuentaOrigen);
                ps.setLong(4, idEst);
                ps.setLong(5, idQr);
                ps.setBigDecimal(6, importe);
                ps.setString(7, clave);
                ps.executeUpdate();
            }
            String cambio = "";
            if (convierte) {
                try (PreparedStatement ps = cn.prepareStatement("INSERT INTO conversiones_pago (id_pago, importe_origen, "
                        + "moneda_origen, tasa) SELECT id_pago, ?, ?, ? FROM pagos WHERE referencia = ?")) {
                    ps.setBigDecimal(1, descuento);
                    ps.setString(2, moneda);
                    ps.setBigDecimal(3, tasa);
                    ps.setString(4, referencia);
                    ps.executeUpdate();
                }
                cambio = " Se descontaron " + descuento + " " + moneda + " (1 USD = " + tasa.toPlainString() + " " + moneda + ").";
            }
            auditar(cn, canal, "PAGO_QR", referencia + " USD " + importe + cambio);
            if (convierte) {
                Tasas.registrar(cn, canal, cuentaOrigen, origen.contador, receptora, destino.contador,
                        descuento + " " + moneda + " = " + importe + " USD");
            }
            cn.commit();
            return new ResultadoPago(true, "Pago realizado." + cambio, referencia, origen.saldo.doubleValue());
        } catch (Rechazo r) {
            deshacer(cn);
            return ResultadoPago.error(r.getMessage());
        } catch (SQLException e) {
            deshacer(cn);
            throw e;
        } finally {
            cerrar(cn);
        }
    }

    public List<Pago> historialPagos(String cuenta) throws SQLException {
        List<Pago> lista = new ArrayList<>();
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");
        try (Connection cn = AccesoDB.getConnection();
                PreparedStatement ps = cn.prepareStatement("SELECT p.referencia, COALESCE(p.fecha_pago, p.fecha_creacion), "
                        + "p.id_cuenta_origen, e.nombre, p.importe, p.estado FROM pagos p JOIN establecimientos e "
                        + "ON e.id_establecimiento = p.id_establecimiento WHERE p.id_cuenta_origen = ? "
                        + "OR e.id_cuenta_receptora = ? ORDER BY p.id_pago DESC")) {
            ps.setString(1, cuenta);
            ps.setString(2, cuenta);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp f = rs.getTimestamp(2);
                    lista.add(new Pago(rs.getString(1), f == null ? "" : iso.format(f), rs.getString(3), rs.getString(4),
                            rs.getBigDecimal(5).doubleValue(), rs.getString(6)));
                }
            }
        }
        return lista;
    }

    /** Reverso autorizado por un empleado: devuelve el dinero y deja los movimientos compensatorios. */
    public ResultadoPago reversarPago(String referencia, String usuario, String clave) throws SQLException {
        if (usuario == null || clave == null || !new EurekaService().login(usuario, clave)) {
            return ResultadoPago.error("Usuario o clave de empleado incorrectos.");
        }
        Connection cn = AccesoDB.getConnection();
        try {
            cn.setAutoCommit(false);
            String origenCta, receptora, estado;
            BigDecimal importe;
            try (PreparedStatement ps = cn.prepareStatement("SELECT p.id_cuenta_origen, e.id_cuenta_receptora, p.importe, "
                    + "p.estado FROM pagos p JOIN establecimientos e ON e.id_establecimiento = p.id_establecimiento "
                    + "WHERE p.referencia = ? FOR UPDATE")) {
                ps.setString(1, referencia);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new Rechazo("El pago no existe.");
                    }
                    origenCta = rs.getString(1);
                    receptora = rs.getString(2);
                    importe = rs.getBigDecimal(3);
                    estado = rs.getString(4);
                }
            }
            if (!"COMPLETADO".equals(estado)) {
                throw new Rechazo("El pago ya fue reversado.");
            }
            Map<String, Fila> cuentas = bloquear(cn, origenCta, receptora);
            Fila cliente = cuentas.get(origenCta), comercio = cuentas.get(receptora);
            if (cliente == null || comercio == null || !"ACTIVO".equals(cliente.estado) || !"ACTIVO".equals(comercio.estado)) {
                throw new Rechazo("Una de las cuentas no está activa.");
            }
            if (comercio.saldo.compareTo(importe) < 0) {
                throw new Rechazo("El comercio no tiene saldo suficiente para el reverso.");
            }
            BigDecimal devuelto = importe;
            if (!DOLARES.equals(cliente.moneda)) {
                // Se devuelve exactamente lo descontado, aunque la tasa haya cambiado
                try (PreparedStatement ps = cn.prepareStatement("SELECT c.importe_origen FROM conversiones_pago c "
                        + "JOIN pagos p ON p.id_pago = c.id_pago WHERE p.referencia = ?")) {
                    ps.setString(1, referencia);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new Rechazo("No se encontró la conversión de este pago.");
                        }
                        devuelto = rs.getBigDecimal(1);
                    }
                }
            }
            asentar(cn, receptora, comercio, "013", importe, true, origenCta);
            asentar(cn, origenCta, cliente, "014", devuelto, false, receptora);
            try (PreparedStatement ps = cn.prepareStatement("UPDATE pagos SET estado = 'REVERSADO' WHERE referencia = ?")) {
                ps.setString(1, referencia);
                ps.executeUpdate();
            }
            auditar(cn, usuario, "REVERSO_PAGO_QR", referencia + " (" + canal + ")");
            if (!DOLARES.equals(cliente.moneda)) {
                Tasas.registrar(cn, usuario, receptora, comercio.contador, origenCta, cliente.contador,
                        importe + " USD = " + devuelto + " " + Tasas.iso(cliente.moneda));
            }
            cn.commit();
            return new ResultadoPago(true, "Pago reversado.", referencia, cliente.saldo.doubleValue());
        } catch (Rechazo r) {
            deshacer(cn);
            return ResultadoPago.error(r.getMessage());
        } catch (SQLException e) {
            deshacer(cn);
            throw e;
        } finally {
            cerrar(cn);
        }
    }

    public Comercio registrarComercio(String nombre, String ruc, String cuenta) throws SQLException {
        String n = nombre == null ? "" : nombre.trim(), r = ruc == null ? "" : ruc.trim();
        if (n.isEmpty() || n.length() > 120) {
            return Comercio.error("El nombre es obligatorio (hasta 120 caracteres).");
        }
        if (!RUC.matcher(r).matches()) {
            return Comercio.error("El RUC debe tener 13 dígitos.");
        }
        Connection cn = AccesoDB.getConnection();
        try {
            cn.setAutoCommit(false);
            try (PreparedStatement ps = cn.prepareStatement(
                    "SELECT 1 FROM Cuenta WHERE chr_cuencodigo = ? AND vch_cuenestado = 'ACTIVO' FOR UPDATE")) {
                ps.setString(1, cuenta);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new Rechazo("La cuenta no existe o no está activa.");
                    }
                }
            }
            try (PreparedStatement ps = cn.prepareStatement(
                    "SELECT ruc = ? FROM establecimientos WHERE ruc = ? OR id_cuenta_receptora = ?")) {
                ps.setString(1, r);
                ps.setString(2, r);
                ps.setString(3, cuenta);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new Rechazo(rs.getBoolean(1) ? "Ya existe un comercio con ese RUC."
                                : "Esa cuenta ya recibe pagos de otro comercio.");
                    }
                }
            }
            long id;
            try (PreparedStatement ps = cn.prepareStatement("INSERT INTO establecimientos (nombre, ruc, id_cuenta_receptora) "
                    + "VALUES (?, ?, ?)", PreparedStatement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, n);
                ps.setString(2, r);
                ps.setString(3, cuenta);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    rs.next();
                    id = rs.getLong(1);
                }
            }
            String token = UUID.randomUUID().toString();
            try (PreparedStatement ps = cn.prepareStatement("INSERT INTO codigos_qr (id_establecimiento, token) VALUES (?, ?)")) {
                ps.setLong(1, id);
                ps.setString(2, token);
                ps.executeUpdate();
            }
            auditar(cn, canal, "ALTA_COMERCIO", n + " " + r + " cuenta " + cuenta);
            cn.commit();
            return new Comercio(id, n, r, cuenta, PREFIJO + token);
        } catch (Rechazo e) {
            deshacer(cn);
            return Comercio.error(e.getMessage());
        } catch (SQLException e) {
            deshacer(cn);
            // Un alta simultánea con el mismo RUC o cuenta choca con las restricciones UNIQUE
            if (e.getSQLState() != null && e.getSQLState().startsWith("23")) {
                return Comercio.error("Ya existe un comercio con ese RUC o esa cuenta.");
            }
            throw e;
        } finally {
            cerrar(cn);
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static void deshacer(Connection cn) {
        try {
            if (!cn.getAutoCommit()) {
                cn.rollback();
            }
        } catch (SQLException ignorada) {
        }
    }

    private static void cerrar(Connection cn) {
        try {
            cn.close();
        } catch (SQLException ignorada) {
        }
    }
}
