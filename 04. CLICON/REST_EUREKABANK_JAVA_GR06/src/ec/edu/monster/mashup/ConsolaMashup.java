package ec.edu.monster.mashup;

import java.io.Console;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/**
 * Opciones mashup del menú de consola (mismo tema que las consolas EurekaBank): conversión con Frankfurter, pago QR,
 * historial con reverso y agencias cercanas con la ruta de OSRM. Copia única en _MASHUP_COMUN/java.
 */
public final class ConsolaMashup {

    private static final boolean COLOR = System.console() != null;
    // Paleta "Monstruos" (diseno/LEEME.md): violeta, turquesa y amarillo
    private static final String MORADO = c("94"), VERDE = c("96"), NARANJA = c("93"), ROJO = c("91"), RESET = c("0");

    private final Scanner sc;
    private final Mashup.Servicio servicio;
    private final String usuario;

    public ConsolaMashup(Scanner sc, Mashup.Servicio servicio, String usuario) {
        this.sc = sc;
        this.servicio = servicio;
        this.usuario = usuario;
    }

    private static String c(String code) { return COLOR ? "\u001B[" + code + "m" : ""; }
    private void titulo(String t) {
        System.out.println();
        System.out.println(VERDE + "  ▌ " + t.toUpperCase() + NARANJA + "   [" + servicio.nodo() + "]" + RESET);
        System.out.println(MORADO + "  ──────────────────────────────────────────────────" + RESET);
    }
    private static void linea(String t) { System.out.println("  " + t); }
    private static void ok(String m) { System.out.println(VERDE + "  ■ " + m + RESET); }
    private static void error(String m) { System.out.println(ROJO + "  ■ " + m + RESET); }
    private static void aviso(String m) { System.out.println(NARANJA + "  ■ " + m + RESET); }
    private String pedir(String p) {
        System.out.print("  " + NARANJA + "» " + RESET + p + ": ");
        return sc.hasNextLine() ? sc.nextLine().trim() : "";
    }

    /** Opciones que el menú principal agrega a continuación de las suyas. */
    public static void imprimirOpciones(int primera) {
        String[] textos = {"Conversión de monedas (Frankfurter)", "Pagar con código QR",
            "Historial y reverso de pagos QR", "Agencias cercanas y ruta (OSRM)"};
        for (int i = 0; i < textos.length; i++) {
            System.out.println("  " + NARANJA + "[" + (primera + i) + "]" + RESET + " " + textos[i]);
        }
    }

    /** Ejecuta la opción n (0 = conversión ... 3 = agencias). Nunca deja escapar una excepción al menú. */
    public void ejecutar(int n) {
        try {
            switch (n) {
                case 0: convertir(); break;
                case 1: pagar(); break;
                case 2: historial(); break;
                case 3: agencias(); break;
                default: error("Opción inválida.");
            }
        } catch (Exception e) {
            error("No se pudo completar: " + e.getMessage());
        }
    }

    void convertir() throws Exception {
        titulo("Conversión de monedas");
        linea("[1] Convertir un monto   [2] Convertir el saldo de una cuenta");
        String op = pedir("Opción");
        if (op.equals("1")) convertirMonto();
        else if (op.equals("2")) convertirSaldo();
        else error("Opción inválida.");
    }

    private void convertirMonto() throws Exception {
        linea(String.join(", ", MashupApis.DIVISAS));
        String monto = pedir("Monto (ej. 10,50)");
        String origen = pedir("De (ej. USD)");
        String destino = pedir("A (ej. EUR)");
        ok(MashupApis.convertir(Locale.ROOT, monto, origen, destino).replace("\n", "\n    "));
    }

    private void convertirSaldo() throws Exception {
        String cuenta = pedir("Cuenta");
        String moneda = servicio.moneda(cuenta);
        if (moneda.isEmpty()) {
            error("La cuenta no existe.");
            return;
        }
        double saldo = servicio.saldo(cuenta);
        ok(String.format(Locale.ROOT, "Saldo: %,.2f %s", saldo, moneda));
        List<String> destinos = new ArrayList<>();
        if (!moneda.equals("USD")) destinos.add("USD");
        for (String m : MashupApis.MONEDAS) if (!m.equals(moneda)) destinos.add(m);
        boolean respaldo = false;
        for (String destino : destinos) {
            try {
                MashupApis.Tasa t = MashupApis.tasa(moneda, destino);
                respaldo |= t.deRespaldo;
                linea(String.format(Locale.ROOT, "%s  %,18.2f   (1 %s = %.5f %s)", destino, saldo * t.valor, moneda, t.valor, destino));
            } catch (java.io.IOException e) {
                error(destino + ": Frankfurter no respondió; intente más tarde.");
            }
        }
        if (respaldo) aviso("Algunas tasas son las últimas conocidas: Frankfurter no respondió.");
        linea("Tasas de referencia de Frankfurter (BCE); no son una cotización de compra o venta.");
    }

    void pagar() throws Exception {
        titulo("Pagar con QR");
        Mashup.Comercio comercio;
        while (true) {
            String contenido = pedir("Contenido del QR (Enter para ver los comercios, 0 para volver)");
            if (contenido.equals("0")) return;
            if (contenido.isEmpty()) {
                for (Mashup.Comercio c : servicio.comercios()) linea(c.nombre + "  →  " + c.contenidoQr);
                continue;
            }
            comercio = servicio.consultarQR(contenido);
            if (comercio.exito) break;
            error(comercio.mensaje);
        }
        ok("Comercio: " + comercio.nombre + "  (RUC " + comercio.ruc + ", cuenta " + comercio.cuenta + ")");
        String cuenta = pedir("Cuenta de origen");
        double importe;
        while (true) {
            try {
                importe = MashupApis.leerImporte(pedir("Importe en USD (ej. 10,50)"));
                break;
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
            }
        }
        String texto = String.format(Locale.ROOT, "%.2f", importe);
        if (!pedir("¿Pagar " + texto + " USD a " + comercio.nombre + " desde " + cuenta + "? (S/N)").equalsIgnoreCase("S")) {
            aviso("Pago cancelado.");
            return;
        }
        String clave = MashupApis.nuevaClave();
        while (true) {
            try {
                Mashup.Resultado r = servicio.pagar(cuenta, comercio.contenidoQr, texto, clave);
                if (!r.exito) {
                    error(r.mensaje);
                    return;
                }
                titulo("Comprobante");
                linea("Referencia : " + r.referencia);
                linea("Comercio   : " + comercio.nombre);
                linea("Importe    : " + texto + " USD");
                linea(String.format(Locale.ROOT, "Saldo nuevo: %,.2f", r.saldo));
                ok(r.mensaje);
                return;
            } catch (Exception e) {
                // Reintentar con la misma clave nunca cobra dos veces
                error("Sin respuesta del servidor: " + e.getMessage());
                if (!pedir("¿Reintentar el mismo pago? No se cobrará dos veces (S/N)").equalsIgnoreCase("S")) return;
            }
        }
    }

    void historial() throws Exception {
        titulo("Historial de pagos QR");
        String cuenta = pedir("Cuenta (del cliente o del comercio)");
        List<Mashup.Pago> pagos = servicio.historial(cuenta);
        if (pagos.isEmpty()) {
            aviso("No hay pagos QR de esa cuenta.");
            return;
        }
        for (Mashup.Pago p : pagos) {
            linea(String.format(Locale.ROOT, "%-22s %-19s %-9s %-24s %10.2f  %s", p.referencia,
                    p.fecha.replace('T', ' '), p.cuentaOrigen, p.comercio, p.importe, p.estado));
        }
        String ref = pedir("Referencia a reversar (Enter para volver)");
        if (ref.isEmpty()) return;
        String empleado = pedir("Usuario del empleado que autoriza [" + usuario + "]");
        if (empleado.isEmpty()) empleado = usuario;
        Console consola = System.console();
        String clave = consola != null ? new String(consola.readPassword("  » Clave: ")) : pedir("Clave");
        Mashup.Resultado r = servicio.reversar(ref, empleado, clave);
        if (r.exito) ok(r.mensaje); else error(r.mensaje);
    }

    void agencias() throws Exception {
        titulo("Agencias cercanas");
        final List<Mashup.Agencia> lista = servicio.agencias();
        if (lista.isEmpty()) {
            aviso("No hay agencias activas.");
            return;
        }
        final double lat, lon;
        String t = pedir("Su latitud (ej. -0,2105; Enter para partir desde una agencia)");
        if (t.isEmpty()) {
            for (int i = 0; i < lista.size(); i++) linea("[" + (i + 1) + "] " + lista.get(i).nombre);
            Mashup.Agencia a = elegir(lista, "Agencia de partida");
            if (a == null) return;
            lat = a.latitud;
            lon = a.longitud;
        } else {
            try {
                lat = Double.parseDouble(t.replace(',', '.'));
                lon = Double.parseDouble(pedir("Su longitud (ej. -78,4910)").replace(',', '.'));
            } catch (NumberFormatException e) {
                error("Coordenada inválida.");
                return;
            }
        }
        List<Mashup.Agencia> orden = new ArrayList<>(lista);
        Collections.sort(orden, new Comparator<Mashup.Agencia>() {
            public int compare(Mashup.Agencia a, Mashup.Agencia b) {
                return Double.compare(MashupApis.haversineKm(lat, lon, a.latitud, a.longitud),
                        MashupApis.haversineKm(lat, lon, b.latitud, b.longitud));
            }
        });
        for (int i = 0; i < orden.size(); i++) {
            Mashup.Agencia a = orden.get(i);
            linea(String.format(Locale.ROOT, "[%d] %-30s %6.1f km  %s · %s", i + 1, a.nombre,
                    MashupApis.haversineKm(lat, lon, a.latitud, a.longitud), a.direccion, a.horario));
        }
        Mashup.Agencia destino = elegir(orden, "Agencia para ver la ruta (Enter para volver)");
        if (destino == null) return;
        java.util.Map<String, MashupApis.Ruta> rutas = MashupApis.rutas(lat, lon, destino.latitud, destino.longitud);
        titulo("Rutas a " + destino.nombre);
        List<String> tipos = new ArrayList<>(rutas.keySet());
        if (!rutas.get(tipos.get(0)).exacta) {
            aviso(String.format(Locale.ROOT, "El servicio de rutas no respondió. Distancia en línea recta: %.1f km", rutas.get(tipos.get(0)).distanciaKm));
            return;
        }
        for (int i = 0; i < tipos.size(); i++) {
            MashupApis.Ruta x = rutas.get(tipos.get(i));
            linea(String.format(Locale.ROOT, "[%d] %-11s %6.1f km · %.0f min en auto", i + 1, tipos.get(i), x.distanciaKm, x.minutos));
        }
        if (tipos.size() < 3) aviso("No se pudieron calcular los otros tipos de ruta.");
        while (true) {
            String t2 = pedir("Ruta para ver las indicaciones (Enter para volver)");
            if (t2.isEmpty()) return;
            if (!t2.matches("[1-" + tipos.size() + "]")) {
                error("Número fuera de la lista.");
                continue;
            }
            String tipo = tipos.get(Integer.parseInt(t2) - 1);
            MashupApis.Ruta r = rutas.get(tipo);
            ok(String.format(Locale.ROOT, "%s: %.1f km · %.0f min", tipo, r.distanciaKm, r.minutos));
            for (int i = 0; i < r.pasos.size(); i++) linea((i + 1) + ". " + r.pasos.get(i));
        }
    }

    private Mashup.Agencia elegir(List<Mashup.Agencia> lista, String p) {
        String t = pedir(p);
        try {
            int n = Integer.parseInt(t);
            if (n >= 1 && n <= lista.size()) return lista.get(n - 1);
        } catch (NumberFormatException ignorada) {
        }
        if (!t.isEmpty()) error("Número fuera de la lista.");
        return null;
    }
}
