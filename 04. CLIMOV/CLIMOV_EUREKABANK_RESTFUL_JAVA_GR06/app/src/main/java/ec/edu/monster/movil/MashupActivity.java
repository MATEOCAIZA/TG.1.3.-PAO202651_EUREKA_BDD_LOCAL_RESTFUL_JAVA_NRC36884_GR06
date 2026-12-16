package ec.edu.monster.movil;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import com.google.zxing.qrcode.QRCodeWriter;
import ec.edu.monster.mashup.Mashup;
import ec.edu.monster.mashup.MashupApis;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantallas mashup del móvil: conversión, pago QR (cámara o texto), historial y reverso, comercios con su QR y
 * agencias con mapa, GPS y ruta. Diseño "Monstruos" (_MASHUP_COMUN/diseno/LEEME.md).
 * Copia única en _MASHUP_COMUN/android; cada app pone su ServicioMovil (SOAP o REST).
 */
public class MashupActivity extends Activity {

    private static final int FONDO = 0xFF151420, PANEL = 0xFF142C55, CAMPO = 0xFF1D203B, TURQUESA = 0xFF71D8E7,
            AZUL = 0xFF4092B9, VIOLETA = 0xFF5B4FC4, AMARILLO = 0xFFF2C230, TEXTO = 0xFFEAF7FB, ROJO = 0xFFFF6B7D;
    private static final int PEDIR_UBICACION = 7, AGENCIAS = 4;
    private static final String SITIO = "https://eurekabank.example/";

    private interface Tarea<T> { T ejecutar() throws Exception; }
    private interface Listo<T> { void mostrar(T r); }

    private Mashup.Servicio servicio;
    private String usuario;
    private FrameLayout cuerpo;
    private TextView estado;
    private final List<Button> pestanas = new ArrayList<>();
    private EditText contenidoQr;
    private Mashup.Comercio elegido;
    private int pantalla;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        servicio = ServicioMovil.crear();
        usuario = getIntent().getStringExtra("usuario");
        int color = 0xFF000000 | Mashup.color(servicio.nodo());

        LinearLayout raiz = columna(0);
        raiz.setFitsSystemWindows(true);
        raiz.setBackgroundColor(FONDO);

        FrameLayout cab = new FrameLayout(this);
        ImageView foto = new ImageView(this);
        foto.setImageResource(R.drawable.sulley_banner);
        foto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        foto.setContentDescription("EurekaBank Monster");
        cab.addView(foto, new FrameLayout.LayoutParams(-1, -1));
        TextView marca = texto("■ " + servicio.nodo(), 17, color);
        marca.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        marca.setBackground(caja(0xE6151420, color));
        marca.setPadding(dp(10), dp(4), dp(10), dp(4));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, dp(10), dp(10));
        cab.addView(marca, lp);
        raiz.addView(cab, new LinearLayout.LayoutParams(-1, dp(150)));
        View linea = new View(this);
        linea.setBackgroundColor(color);
        raiz.addView(linea, new LinearLayout.LayoutParams(-1, dp(4)));

        LinearLayout barra = new LinearLayout(this);
        String[] nombres = {"Conversión", "Pagar QR", "Historial", "Comercios", "Agencias"};
        for (int i = 0; i < nombres.length; i++) {
            final int n = i;
            Button t = boton(nombres[i], v -> abrir(n));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(4), dp(6), dp(4), dp(6));
            barra.addView(t, p);
            pestanas.add(t);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(barra);
        raiz.addView(hs);
        estado = texto(" ", 14, AMARILLO);
        estado.setPadding(dp(14), dp(2), dp(14), dp(6));
        raiz.addView(estado);
        cuerpo = new FrameLayout(this);
        raiz.addView(cuerpo, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(raiz);
        abrir(0);
    }

    private void abrir(int n) {
        pantalla = n;
        elegido = null;
        for (int i = 0; i < pestanas.size(); i++) pestanas.get(i).setBackground(caja(i == n ? VIOLETA : AZUL, TURQUESA));
        estado.setText(" ");
        cuerpo.removeAllViews();
        switch (n) {
            case 0: conversion(); break;
            case 1: pagar(); break;
            case 2: historial(); break;
            case 3: comercios(); break;
            default: agencias();
        }
    }

    // ── Piezas ──────────────────────────────────────────────────────────

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable caja(int fondo, int borde) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fondo);
        g.setStroke(dp(1), borde);
        g.setCornerRadius(dp(6));
        return g;
    }

    private LinearLayout columna(int margen) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(margen), dp(margen), dp(margen), dp(margen));
        return l;
    }

    private LinearLayout pagina() {
        LinearLayout l = columna(14);
        ScrollView s = new ScrollView(this);
        s.addView(l);
        cuerpo.addView(s);
        return l;
    }

    private LinearLayout tarjeta(LinearLayout padre) {
        LinearLayout l = columna(12);
        l.setBackground(caja(PANEL, VIOLETA));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(10), 0, 0);
        padre.addView(l, p);
        return l;
    }

    private TextView texto(String t, int sp, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        return v;
    }

    private EditText campo(LinearLayout padre, String etiqueta, int tipo) {
        padre.addView(texto(etiqueta, 13, TEXTO));
        EditText e = new EditText(this);
        e.setInputType(tipo);
        e.setTextColor(TURQUESA);
        e.setBackground(caja(CAMPO, VIOLETA));
        e.setContentDescription(etiqueta);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(3), 0, dp(8));
        padre.addView(e, p);
        return e;
    }

    private Spinner monedas(LinearLayout padre, String etiqueta, int elegida) {
        padre.addView(texto(etiqueta, 13, TEXTO));
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, MashupApis.DIVISAS) {
            @Override public View getView(int i, View v, ViewGroup g) {
                TextView t = (TextView) super.getView(i, v, g);
                t.setTextColor(TURQUESA);
                return t;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(elegida);
        s.setBackground(caja(CAMPO, VIOLETA));
        s.setContentDescription(etiqueta);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(44));
        p.setMargins(0, dp(3), 0, dp(8));
        padre.addView(s, p);
        return s;
    }

    private Button boton(String t, View.OnClickListener alPulsar) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackground(caja(AZUL, TURQUESA));
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setOnClickListener(alPulsar);
        return b;
    }

    private void agregar(LinearLayout padre, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(4));
        padre.addView(v, p);
    }

    private void aviso(boolean ok, String m) {
        estado.setTextColor(ok ? TURQUESA : ROJO);
        estado.setText(m);
    }

    private <T> void fondo(Tarea<T> tarea, Listo<T> listo) {
        fondo(tarea, listo, e -> aviso(false, "No se pudo completar: " + e.getMessage()));
    }

    /** Llama al servidor fuera del hilo de la pantalla; descarta la respuesta si ya se cambió de pestaña. */
    private <T> void fondo(Tarea<T> tarea, Listo<T> listo, Listo<Exception> fallo) {
        final int desde = pantalla;
        estado.setTextColor(AMARILLO);
        estado.setText("Consultando…");
        new Thread(() -> {
            try {
                T r = tarea.ejecutar();
                runOnUiThread(() -> {
                    if (isDestroyed() || desde != pantalla) return;
                    estado.setText(" ");
                    listo.mostrar(r);
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (!isDestroyed() && desde == pantalla) fallo.mostrar(e); });
            }
        }).start();
    }

    private static String dinero(double v) { return String.format(Locale.getDefault(), "%,.2f", v); }

    // ── Conversión ──────────────────────────────────────────────────────

    private void conversion() {
        LinearLayout p = pagina(), libre = tarjeta(p), form = tarjeta(p), lista = tarjeta(p);
        EditText monto = campo(libre, "Monto (ej. 10,50)", InputType.TYPE_CLASS_PHONE); // teclado con coma y punto
        Spinner de = monedas(libre, "De", 0), a = monedas(libre, "A", 1);
        TextView resultado = texto("", 20, TURQUESA);
        Button convertirMonto = boton("Convertir monto", v -> {
            String m = monto.getText().toString(), o = (String) de.getSelectedItem(), d = (String) a.getSelectedItem();
            resultado.setText("");
            fondo(() -> MashupApis.convertir(Locale.getDefault(), m, o, d), resultado::setText);
        });
        agregar(libre, convertirMonto);
        agregar(libre, boton("⇄ Invertir monedas", v -> {
            int i = de.getSelectedItemPosition();
            de.setSelection(a.getSelectedItemPosition());
            a.setSelection(i);
            resultado.setText("");
            if (monto.length() > 0) convertirMonto.performClick();
        }));
        agregar(libre, resultado);
        EditText cuenta = campo(form, "o el saldo de una cuenta", InputType.TYPE_CLASS_NUMBER);
        agregar(form, boton("Convertir saldo", v -> {
            String c = cuenta.getText().toString().trim();
            fondo(() -> convertir(c), lineas -> {
                lista.removeAllViews();
                for (int i = 0; i < lineas.size(); i++) agregar(lista, texto(lineas.get(i), i == 0 ? 20 : 15, i == 0 ? TURQUESA : TEXTO));
                aviso(true, "Tasas de referencia de Frankfurter (BCE).");
            });
        }));
    }

    private List<String> convertir(String cuenta) throws Exception {
        String moneda = servicio.moneda(cuenta);
        if (moneda.isEmpty()) throw new Exception("la cuenta no existe.");
        double saldo = servicio.saldo(cuenta);
        List<String> lineas = new ArrayList<>(), destinos = new ArrayList<>();
        lineas.add("Saldo: " + dinero(saldo) + " " + moneda);
        if (!moneda.equals("USD")) destinos.add("USD");
        for (String d : MashupApis.MONEDAS) if (!d.equals(moneda)) destinos.add(d);
        for (String d : destinos) {
            try {
                MashupApis.Tasa t = MashupApis.tasa(moneda, d);
                lineas.add(d + "   " + dinero(saldo * t.valor) + "\n1 " + moneda + " = "
                        + String.format(Locale.ROOT, "%.5f", t.valor) + " " + d + (t.deRespaldo ? "  (última conocida)" : ""));
            } catch (IOException e) {
                lineas.add(d + "   Frankfurter no respondió");
            }
        }
        return lineas;
    }

    // ── Pagar con QR ────────────────────────────────────────────────────

    private void pagar() {
        LinearLayout p = pagina(), leer = tarjeta(p), pago = tarjeta(p);
        agregar(leer, boton("Escanear con la cámara", v -> new IntentIntegrator(this)
                .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE).setPrompt("Apunte al QR del comercio")
                .setBeepEnabled(false).setOrientationLocked(false).initiateScan()));
        contenidoQr = campo(leer, "o pegue el contenido del QR", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView comercio = texto("Comercio: —", 15, AMARILLO);
        agregar(leer, boton("Consultar comercio", v -> fondo(() -> servicio.consultarQR(contenidoQr.getText().toString()), c -> {
            elegido = c.exito ? c : null;
            comercio.setText(c.exito ? "Comercio: " + c.nombre + "\nRUC " + c.ruc + " · cuenta " + c.cuenta : "Comercio: —");
            aviso(c.exito, c.exito ? "Comercio verificado." : c.mensaje);
        })));
        agregar(leer, comercio);

        EditText cuenta = campo(pago, "Cuenta de origen", InputType.TYPE_CLASS_NUMBER);
        EditText importe = campo(pago, "Importe USD (ej. 10,50)", InputType.TYPE_CLASS_PHONE); // teclado con coma y punto
        TextView comprobante = texto("", 15, TEXTO);
        comprobante.setTypeface(Typeface.MONOSPACE);
        agregar(pago, boton("Pagar", v -> {
            final Mashup.Comercio c = elegido;
            if (c == null) {
                aviso(false, "Primero consulte un QR válido.");
                return;
            }
            final String imp;
            try {
                imp = String.format(Locale.ROOT, "%.2f", MashupApis.leerImporte(importe.getText().toString()));
            } catch (IllegalArgumentException e) {
                aviso(false, e.getMessage());
                return;
            }
            String origen = cuenta.getText().toString().trim();
            new AlertDialog.Builder(this).setTitle("Confirmar pago")
                    .setMessage("¿Pagar " + imp + " USD a " + c.nombre + " desde la cuenta " + origen + "?")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Pagar", (d, w) -> enviarPago(v, comprobante, origen, c, imp, MashupApis.nuevaClave())).show();
        }));
        agregar(pago, comprobante);
    }

    /** Un fallo de red ofrece reintentar con la misma clave: el servidor no cobra dos veces. */
    private void enviarPago(View boton, TextView comprobante, String origen, Mashup.Comercio c, String importe, String clave) {
        boton.setEnabled(false);
        fondo(() -> servicio.pagar(origen, c.contenidoQr, importe, clave), r -> {
            boton.setEnabled(true);
            aviso(r.exito, r.mensaje);
            if (r.exito) {
                comprobante.setText("COMPROBANTE DE PAGO QR\nReferencia: " + r.referencia + "\nComercio: " + c.nombre
                        + "\nCuenta: " + origen + "\nImporte: " + importe + " USD\nSaldo nuevo: " + dinero(r.saldo));
            }
        }, e -> {
            boton.setEnabled(true);
            aviso(false, "Pago no confirmado: revise el historial antes de volver a pagar.");
            new AlertDialog.Builder(this).setTitle("Sin respuesta del servidor")
                    .setMessage("¿Reintentar el mismo pago? No se cobrará dos veces.")
                    .setNegativeButton("No", null)
                    .setPositiveButton("Reintentar", (d, w) -> enviarPago(boton, comprobante, origen, c, importe, clave)).show();
        });
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent datos) {
        IntentResult r = IntentIntegrator.parseActivityResult(pedido, resultado, datos);
        if (r == null) {
            super.onActivityResult(pedido, resultado, datos);
        } else if (r.getContents() != null && contenidoQr != null) {
            contenidoQr.setText(r.getContents());
            aviso(true, "QR leído: pulse Consultar comercio.");
        }
    }

    // ── Historial y reverso ─────────────────────────────────────────────

    private void historial() {
        LinearLayout p = pagina(), form = tarjeta(p), lista = columna(0);
        EditText cuenta = campo(form, "Cuenta (cliente o comercio)", InputType.TYPE_CLASS_NUMBER);
        agregar(form, boton("Buscar pagos", v -> cargarHistorial(lista, cuenta.getText().toString().trim(), null)));
        p.addView(lista);
    }

    private void cargarHistorial(LinearLayout lista, String cuenta, String mensaje) {
        fondo(() -> servicio.historial(cuenta), pagos -> {
            lista.removeAllViews();
            for (Mashup.Pago x : pagos) {
                LinearLayout t = tarjeta(lista);
                agregar(t, texto(x.comercio + "   " + dinero(x.importe) + " USD", 16, TURQUESA));
                String fecha = x.fecha.length() > 19 ? x.fecha.substring(0, 19) : x.fecha;
                agregar(t, texto(x.referencia + "\n" + fecha.replace('T', ' ') + " · desde " + x.cuentaOrigen + "\n" + x.estado, 13, TEXTO));
                if ("COMPLETADO".equals(x.estado)) agregar(t, boton("Reversar", v -> reversar(lista, cuenta, x.referencia)));
            }
            if (mensaje != null) aviso(true, mensaje);
            else if (pagos.isEmpty()) aviso(false, "No hay pagos QR de esa cuenta.");
        });
    }

    private void reversar(LinearLayout lista, String cuenta, String referencia) {
        LinearLayout f = columna(18);
        f.setBackgroundColor(PANEL);
        EditText u = campo(f, "Empleado que autoriza", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        u.setText(usuario);
        EditText k = campo(f, "Clave", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Reversar " + referencia).setView(f)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Reversar", (d, w) -> {
                    String usu = u.getText().toString().trim(), cla = k.getText().toString();
                    fondo(() -> servicio.reversar(referencia, usu, cla), r -> {
                        if (r.exito) cargarHistorial(lista, cuenta, r.mensaje);
                        else aviso(false, r.mensaje);
                    });
                }).show();
    }

    // ── Comercios ───────────────────────────────────────────────────────

    private void comercios() {
        LinearLayout p = pagina(), lista = columna(0);
        p.addView(lista);
        LinearLayout form = tarjeta(p);
        agregar(form, texto("Nuevo comercio", 17, TURQUESA));
        EditText nombre = campo(form, "Nombre del comercio", InputType.TYPE_CLASS_TEXT);
        EditText ruc = campo(form, "RUC (13 dígitos)", InputType.TYPE_CLASS_NUMBER);
        EditText cuenta = campo(form, "Cuenta receptora", InputType.TYPE_CLASS_NUMBER);
        agregar(form, boton("Registrar comercio", v -> {
            String n = nombre.getText().toString(), r = ruc.getText().toString(), c = cuenta.getText().toString().trim();
            fondo(() -> servicio.registrarComercio(n, r, c), x -> {
                if (x.exito) cargarComercios(lista, "Comercio registrado.");
                else aviso(false, x.mensaje);
            });
        }));
        cargarComercios(lista, null);
    }

    private void cargarComercios(LinearLayout lista, String mensaje) {
        fondo(() -> servicio.comercios(), l -> {
            lista.removeAllViews();
            for (Mashup.Comercio c : l) {
                LinearLayout t = tarjeta(lista);
                agregar(t, texto(c.nombre, 17, TURQUESA));
                agregar(t, texto("RUC " + c.ruc + " · cuenta " + c.cuenta, 13, TEXTO));
                ImageView img = new ImageView(this);
                img.setImageBitmap(imagenQr(c.contenidoQr, 480));
                img.setContentDescription("Código QR de " + c.nombre);
                t.addView(img, new LinearLayout.LayoutParams(dp(200), dp(200)));
                TextView contenido = texto(c.contenidoQr, 12, AMARILLO);
                contenido.setTextIsSelectable(true);
                agregar(t, contenido);
            }
            if (mensaje != null) aviso(true, mensaje);
        });
    }

    private static Bitmap imagenQr(String contenido, int lado) {
        try {
            BitMatrix m = new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, lado, lado);
            int[] px = new int[lado * lado];
            for (int i = 0; i < px.length; i++) px[i] = m.get(i % lado, i / lado) ? Color.BLACK : Color.WHITE;
            return Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888);
        } catch (WriterException e) {
            throw new IllegalStateException(e);
        }
    }

    // ── Agencias, GPS y ruta ────────────────────────────────────────────

    private boolean hayUbicacion() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void agencias() {
        if (hayUbicacion()) mapa();
        else requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, PEDIR_UBICACION);
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permisos, int[] resultados) {
        if (pedido == PEDIR_UBICACION && pantalla == AGENCIAS) mapa(); // sin permiso se ve el mapa, pero no la ruta
    }

    private void mapa() {
        fondo(() -> {
            List<Mashup.Agencia> lista = servicio.agencias();
            String datos = "<script>window.NODO='" + servicio.nodo() + "';window.AGENCIAS=" + Mashup.json(lista).replace("<", "\\u003c") + ";</script>\n";
            return leer(getAssets().open("mapa.html")).replace("<script src=\"https://unpkg.com/leaflet", datos + "<script src=\"https://unpkg.com/leaflet")
                    .getBytes(StandardCharsets.UTF_8);
        }, pagina -> {
            cuerpo.removeAllViews();
            WebView web = new WebView(this);
            web.getSettings().setJavaScriptEnabled(true);
            web.getSettings().setGeolocationEnabled(true);
            // Se sirve desde un https virtual: OpenStreetMap exige Referer y el GPS del WebView exige https
            web.setWebViewClient(new WebViewClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                    return r.getUrl().toString().equals(SITIO + "mapa.html")
                            ? new WebResourceResponse("text/html", "UTF-8", new ByteArrayInputStream(pagina)) : null;
                }
            });
            web.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onGeolocationPermissionsShowPrompt(String origen, GeolocationPermissions.Callback c) {
                    c.invoke(origen, hayUbicacion() && SITIO.startsWith(origen), false);
                }
            });
            cuerpo.addView(web, new FrameLayout.LayoutParams(-1, -1));
            web.loadUrl(SITIO + "mapa.html");
            if (!hayUbicacion()) aviso(false, "Sin permiso de ubicación no se puede calcular la ruta.");
        });
    }

    private static String leer(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) b.write(buf, 0, n);
            return b.toString("UTF-8");
        }
    }
}
