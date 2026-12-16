package ec.edu.monster.mashup;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Pantallas mashup de las webs Java: conversión, pago QR, historial y reverso, comercios y agencias.
 * Copia única en _MASHUP_COMUN/web; cada proyecto pone su ServicioWeb (SOAP o REST).
 */
@WebServlet(name = "MashupServlet", urlPatterns = {"/mashup"})
public class MashupServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        atender(req, resp, false);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        atender(req, resp, true);
    }

    private void atender(HttpServletRequest req, HttpServletResponse resp, boolean post) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession sesion = req.getSession(false);
        if (sesion == null || sesion.getAttribute("usuario") == null) {
            resp.sendRedirect("login.jsp");
            return;
        }
        String csrf = (String) sesion.getAttribute("csrf");
        if (csrf == null) {
            csrf = UUID.randomUUID().toString();
            sesion.setAttribute("csrf", csrf);
        }
        if (post && !csrf.equals(req.getParameter("csrf"))) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Formulario vencido");
            return;
        }
        String p = req.getParameter("p");
        if (p == null || !p.matches("conversion|pagar|historial|comercios|agencias")) {
            p = "conversion";
        }
        req.setAttribute("p", p);
        try {
            Mashup.Servicio servicio = ServicioWeb.crear();
            req.setAttribute("nodo", servicio.nodo());
            String accion = post ? req.getParameter("accion") : null;
            switch (p) {
                case "conversion": conversion(req, servicio); break;
                case "pagar": pagar(req, servicio, accion); break;
                case "historial": historial(req, servicio, accion); break;
                case "comercios": comercios(req, servicio, accion); break;
                default: req.setAttribute("json", Mashup.json(servicio.agencias()).replace("<", "\\u003c"));
            }
        } catch (Exception e) {
            log("mashup " + p, e);
            req.setAttribute("error", "No se pudo completar: " + e.getMessage());
        }
        if (req.getAttribute("nodo") == null) {
            req.setAttribute("nodo", "");
        }
        req.getRequestDispatcher("/WEB-INF/mashup.jsp").forward(req, resp);
    }

    private static String param(HttpServletRequest req, String n) {
        String v = req.getParameter(n);
        return v == null ? "" : v.trim();
    }

    private void conversion(HttpServletRequest req, Mashup.Servicio servicio) throws Exception {
        if (!param(req, "monto").isEmpty()) {
            req.setAttribute("convertido", MashupApis.convertir(java.util.Locale.getDefault(), param(req, "monto"), param(req, "de"), param(req, "a")).split("\n"));
            return;
        }
        String cuenta = param(req, "cuenta");
        if (cuenta.isEmpty()) return;
        String moneda = servicio.moneda(cuenta);
        if (moneda.isEmpty()) {
            req.setAttribute("error", "La cuenta no existe.");
            return;
        }
        double saldo = servicio.saldo(cuenta);
        req.setAttribute("saldo", String.format("%,.2f %s", saldo, moneda));
        List<String> destinos = new ArrayList<>();
        if (!moneda.equals("USD")) destinos.add("USD");
        for (String d : MashupApis.MONEDAS) if (!d.equals(moneda)) destinos.add(d);
        List<String[]> filas = new ArrayList<>();
        for (String d : destinos) {
            try {
                MashupApis.Tasa t = MashupApis.tasa(moneda, d);
                if (t.deRespaldo) req.setAttribute("error", "Algunas tasas son las últimas conocidas: Frankfurter no respondió.");
                filas.add(new String[]{d, String.format("%,.2f", saldo * t.valor), String.format("1 %s = %.5f %s", moneda, t.valor, d)});
            } catch (IOException e) {
                filas.add(new String[]{d, "—", "Frankfurter no respondió"});
            }
        }
        req.setAttribute("filas", filas);
    }

    private void pagar(HttpServletRequest req, Mashup.Servicio servicio, String accion) throws Exception {
        if (accion == null) return;
        Mashup.Comercio comercio = servicio.consultarQR(param(req, "contenido"));
        if (!comercio.exito) {
            req.setAttribute("error", comercio.mensaje);
            return;
        }
        req.setAttribute("comercio", comercio);
        req.setAttribute("clave", MashupApis.nuevaClave());
        if (!accion.equals("pagar")) return;
        String clave = param(req, "clave");
        req.setAttribute("clave", clave); // un reintento usa la misma clave: no cobra dos veces
        String importe;
        try {
            importe = String.format(java.util.Locale.ROOT, "%.2f", MashupApis.leerImporte(param(req, "importe")));
        } catch (IllegalArgumentException e) {
            req.setAttribute("error", e.getMessage());
            return;
        }
        String cuenta = param(req, "cuenta");
        Mashup.Resultado r = servicio.pagar(cuenta, comercio.contenidoQr, importe, clave);
        if (!r.exito) {
            req.setAttribute("error", r.mensaje);
            req.setAttribute("clave", MashupApis.nuevaClave());
            return;
        }
        req.setAttribute("comprobante", new String[][]{{"Referencia", r.referencia}, {"Comercio", comercio.nombre},
            {"Cuenta de origen", cuenta}, {"Importe", importe + " USD"}, {"Saldo nuevo", String.format("%,.2f", r.saldo)}});
        req.setAttribute("ok", r.mensaje);
    }

    private void historial(HttpServletRequest req, Mashup.Servicio servicio, String accion) throws Exception {
        if ("reversar".equals(accion)) {
            Mashup.Resultado r = servicio.reversar(param(req, "referencia"), param(req, "usuarioEmpleado"), param(req, "claveEmpleado"));
            req.setAttribute(r.exito ? "ok" : "error", r.mensaje);
        }
        String cuenta = param(req, "cuenta");
        if (!cuenta.isEmpty()) req.setAttribute("pagos", servicio.historial(cuenta));
    }

    private void comercios(HttpServletRequest req, Mashup.Servicio servicio, String accion) throws Exception {
        if ("registrar".equals(accion)) {
            Mashup.Comercio c = servicio.registrarComercio(param(req, "nombre"), param(req, "ruc"), param(req, "cuentaReceptora"));
            req.setAttribute(c.exito ? "ok" : "error", c.exito ? "Comercio registrado." : c.mensaje);
        }
        req.setAttribute("comercios", servicio.comercios());
    }
}
