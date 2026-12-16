package ec.edu.monster.mashup;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Ventana mashup de los clientes Swing: conversión (Frankfurter), pago QR (ZXing lee la imagen), historial y reverso,
 * comercios con su QR, y agencias con ruta (OSRM) y mapa (mapa.html en el navegador). Diseño "Monstruos"
 * (_MASHUP_COMUN/diseno/LEEME.md). Copia única en _MASHUP_COMUN/java; necesita zxing core y javase 3.5.3.
 */
public class VentanaMashup extends JFrame {

    // Paleta "Monstruos" tomada de la imagen de Sulley
    static final Color FONDO = new Color(0x151420), PANEL = new Color(0x142C55), CAMPO = new Color(0x1D203B),
            TURQUESA = new Color(0x71D8E7), AZUL = new Color(0x4092B9), VIOLETA = new Color(0x5B4FC4),
            AMARILLO = new Color(0xF2C230), TEXTO = new Color(0xEAF7FB), ERROR = new Color(0xFF6B7D);
    static final Font LETRA = new Font("Segoe UI", Font.PLAIN, 14), MONO = new Font("Consolas", Font.PLAIN, 14);

    private final Mashup.Servicio servicio;
    private final String usuario;

    /** Menú "Mashup" para la barra del menú principal de cada cliente Swing. */
    public static JMenuBar menu(final Mashup.Servicio servicio, final String usuario) {
        JMenuBar barra = new JMenuBar();
        JMenu m = new JMenu("Mashup (" + servicio.nodo() + ")");
        String[] titulos = {"Conversión de saldo", "Pagar con QR", "Historial y reverso", "Comercios y QR", "Agencias y rutas"};
        for (int i = 0; i < titulos.length; i++) {
            final int pestana = i;
            JMenuItem item = new JMenuItem(titulos[i]);
            item.addActionListener(e -> new VentanaMashup(servicio, usuario, pestana).setVisible(true));
            m.add(item);
        }
        barra.add(m);
        return barra;
    }

    public VentanaMashup(Mashup.Servicio servicio, String usuario, int pestana) {
        super("[" + (servicio == null ? "" : servicio.nodo()) + "] EurekaBank · Mashup");
        this.servicio = servicio;
        this.usuario = usuario;
        getRootPane().putClientProperty("hud", Boolean.TRUE); // HudTheme no repinta esta ventana
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(980, 680);
        setLocationRelativeTo(null);
        JPanel raiz = new JPanel(new BorderLayout());
        raiz.setBackground(FONDO);
        raiz.add(cabecera(), BorderLayout.NORTH);
        JTabbedPane tabs = new JTabbedPane();
        tabs.setBackground(PANEL);
        tabs.setForeground(TURQUESA);
        tabs.setFont(LETRA.deriveFont(Font.BOLD));
        tabs.addTab("Conversión", conversion());
        tabs.addTab("Pagar QR", pagar());
        tabs.addTab("Historial", historial());
        tabs.addTab("Comercios", comercios());
        tabs.addTab("Agencias", agencias());
        tabs.setSelectedIndex(pestana);
        raiz.add(tabs, BorderLayout.CENTER);
        setContentPane(raiz);
    }

    // ── Piezas de interfaz ────────────────────────────────────────────────────────────────────────────

    private JComponent cabecera() {
        JLabel l = new JLabel("  EUREKABANK · MASHUP  —  usuario " + usuario);
        Color delNodo = new Color(Mashup.color(servicio.nodo()));
        l.setFont(LETRA.deriveFont(Font.BOLD, 20f));
        l.setForeground(Color.WHITE);
        try (InputStream in = VentanaMashup.class.getResourceAsStream("sulley-banner.jpg")) {
            if (in != null) {
                BufferedImage img = ImageIO.read(in);
                int alto = 110, ancho = img.getWidth() * alto / img.getHeight();
                l.setIcon(new ImageIcon(img.getScaledInstance(ancho, alto, Image.SCALE_SMOOTH)));
            }
        } catch (Exception ignorada) {
        }
        l.setOpaque(true);
        l.setBackground(FONDO);
        JLabel marca = new JLabel("■ " + servicio.nodo() + "  ");
        marca.setFont(new Font("Consolas", Font.BOLD, 22));
        marca.setForeground(delNodo);
        JPanel cab = new JPanel(new BorderLayout());
        cab.setBackground(FONDO);
        cab.add(l, BorderLayout.CENTER);
        cab.add(marca, BorderLayout.EAST);
        cab.setBorder(BorderFactory.createMatteBorder(0, 0, 4, 0, delNodo));
        return cab;
    }

    static JPanel panel(java.awt.LayoutManager lm) {
        JPanel p = new JPanel(lm);
        p.setBackground(PANEL);
        p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        return p;
    }

    static JLabel etiqueta(String t) {
        JLabel l = new JLabel(t);
        l.setForeground(TEXTO);
        l.setFont(LETRA);
        return l;
    }

    static JTextField campo(int columnas) {
        JTextField f = new JTextField(columnas);
        f.setBackground(CAMPO);
        f.setForeground(TURQUESA);
        f.setCaretColor(AMARILLO);
        f.setFont(MONO);
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(VIOLETA), BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        return f;
    }

    static JButton boton(String t) {
        JButton b = new JButton(t);
        b.setBackground(AZUL);
        b.setForeground(Color.WHITE);
        b.setFont(LETRA.deriveFont(Font.BOLD));
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(TURQUESA), BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        return b;
    }

    static JTable tabla(DefaultTableModel modelo) {
        JTable t = new JTable(modelo);
        t.setBackground(CAMPO);
        t.setForeground(TEXTO);
        t.setGridColor(VIOLETA);
        t.setFont(MONO);
        t.setRowHeight(24);
        t.setSelectionBackground(VIOLETA);
        t.setSelectionForeground(Color.WHITE);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.getTableHeader().setBackground(PANEL);
        t.getTableHeader().setForeground(TURQUESA);
        t.getTableHeader().setFont(LETRA.deriveFont(Font.BOLD));
        return t;
    }

    static JScrollPane desplazable(JComponent c) {
        JScrollPane s = new JScrollPane(c);
        s.getViewport().setBackground(CAMPO);
        s.setBorder(BorderFactory.createLineBorder(VIOLETA));
        return s;
    }

    static JTextArea texto() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setBackground(CAMPO);
        a.setForeground(TEXTO);
        a.setFont(MONO);
        return a;
    }

    static DefaultTableModel modelo(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    private JLabel estado() {
        JLabel l = etiqueta(" ");
        l.setForeground(AMARILLO);
        return l;
    }

    /** Ejecuta la llamada fuera del hilo de la interfaz y muestra el error en el estado si falla. */
    private <T> void fondo(final JLabel estado, final Callable<T> tarea, final Consumer<T> listo) {
        estado.setForeground(AMARILLO);
        estado.setText("Consultando…");
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return tarea.call(); }
            @Override protected void done() {
                try {
                    T r = get();
                    estado.setText(" ");
                    listo.accept(r);
                } catch (Exception e) {
                    Throwable c = e.getCause() != null ? e.getCause() : e;
                    estado.setForeground(ERROR);
                    estado.setText("No se pudo completar: " + c.getMessage());
                }
            }
        }.execute();
    }

    private static void mensaje(JLabel estado, boolean exito, String m) {
        estado.setForeground(exito ? TURQUESA : ERROR);
        estado.setText(m);
    }

    // ── Conversión ────────────────────────────────────────────────────────────────────────────────────

    private JComponent conversion() {
        JPanel p = panel(new BorderLayout(8, 8));
        JPanel arriba = panel(new FlowLayout(FlowLayout.LEFT));
        JTextField cuenta = campo(10);
        JButton convertir = boton("Convertir");
        arriba.add(etiqueta("Saldo de la cuenta:"));
        arriba.add(cuenta);
        arriba.add(convertir);
        JLabel saldo = etiqueta(" ");
        saldo.setFont(LETRA.deriveFont(Font.BOLD, 18f));
        saldo.setForeground(TURQUESA);
        arriba.add(saldo);
        DefaultTableModel m = modelo("Moneda", "Saldo convertido", "Tasa");
        JLabel estado = estado();

        JPanel libre = panel(new FlowLayout(FlowLayout.LEFT));
        JTextField monto = campo(9);
        JComboBox<String> de = new JComboBox<>(MashupApis.DIVISAS), a = new JComboBox<>(MashupApis.DIVISAS);
        a.setSelectedIndex(1);
        JButton convertirMonto = boton("Convertir"), invertir = boton("Invertir");
        JLabel resultado = etiqueta(" ");
        resultado.setFont(LETRA.deriveFont(Font.BOLD, 18f));
        resultado.setForeground(TURQUESA);
        for (Component c : new Component[]{etiqueta("Monto:"), monto, etiqueta("De:"), de, etiqueta("A:"), a, convertirMonto, invertir}) libre.add(c);
        convertirMonto.addActionListener(e -> {
            String v = monto.getText(), o = (String) de.getSelectedItem(), d = (String) a.getSelectedItem();
            resultado.setText(" ");
            fondo(estado, () -> MashupApis.convertir(Locale.ROOT, v, o, d), r -> resultado.setText(r.replace("\n", "     ")));
        });
        invertir.addActionListener(e -> {
            int i = de.getSelectedIndex();
            de.setSelectedIndex(a.getSelectedIndex());
            a.setSelectedIndex(i);
            resultado.setText(" ");
            if (!monto.getText().trim().isEmpty()) convertirMonto.doClick();
        });
        convertir.addActionListener(e -> fondo(estado, () -> {
            String moneda = servicio.moneda(cuenta.getText().trim());
            if (moneda.isEmpty()) throw new Exception("La cuenta no existe.");
            double s = servicio.saldo(cuenta.getText().trim());
            List<Object[]> filas = new ArrayList<>();
            List<String> destinos = new ArrayList<>();
            if (!moneda.equals("USD")) destinos.add("USD");
            for (String d : MashupApis.MONEDAS) if (!d.equals(moneda)) destinos.add(d);
            boolean respaldo = false;
            for (String d : destinos) {
                try {
                    MashupApis.Tasa t = MashupApis.tasa(moneda, d);
                    respaldo |= t.deRespaldo;
                    filas.add(new Object[]{d, String.format(Locale.ROOT, "%,.2f", s * t.valor), String.format(Locale.ROOT, "1 %s = %.5f %s", moneda, t.valor, d)});
                } catch (java.io.IOException x) {
                    filas.add(new Object[]{d, "—", "Frankfurter no respondió"});
                }
            }
            return new Object[]{String.format(Locale.ROOT, "Saldo: %,.2f %s", s, moneda), filas, respaldo};
        }, r -> {
            saldo.setText((String) r[0]);
            m.setRowCount(0);
            @SuppressWarnings("unchecked") List<Object[]> filas = (List<Object[]>) r[1];
            for (Object[] f : filas) m.addRow(f);
            if ((Boolean) r[2]) mensaje(estado, false, "Algunas tasas son las últimas conocidas: Frankfurter no respondió.");
            else mensaje(estado, true, "Tasas de referencia de Frankfurter (BCE).");
        }));
        JPanel filas = panel(new GridLayout(3, 1));
        JPanel filaResultado = panel(new FlowLayout(FlowLayout.LEFT));
        filaResultado.add(resultado);
        filas.add(libre);
        filas.add(filaResultado);
        filas.add(arriba);
        p.add(filas, BorderLayout.NORTH);
        p.add(desplazable(tabla(m)), BorderLayout.CENTER);
        p.add(estado, BorderLayout.SOUTH);
        return p;
    }

    // ── Pagar con QR ──────────────────────────────────────────────────────────────────────────────────

    static String leerQr(File archivo) throws Exception {
        BufferedImage img = ImageIO.read(archivo);
        if (img == null) throw new Exception("El archivo no es una imagen.");
        try {
            return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img)))).getText();
        } catch (com.google.zxing.NotFoundException e) {
            throw new Exception("No se encontró un código QR en la imagen.");
        }
    }

    private JComponent pagar() {
        JPanel p = panel(new BorderLayout(8, 8));
        JPanel form = panel(new GridLayout(0, 2, 8, 8));
        JTextField qr = campo(40), cuenta = campo(10), importe = campo(10);
        JButton abrir = boton("Abrir imagen del QR…"), consultar = boton("Consultar comercio"), pagar = boton("Pagar");
        JLabel comercio = etiqueta("—");
        comercio.setForeground(AMARILLO);
        form.add(etiqueta("Contenido del QR:")); form.add(qr);
        form.add(abrir); form.add(consultar);
        form.add(etiqueta("Comercio:")); form.add(comercio);
        form.add(etiqueta("Cuenta de origen:")); form.add(cuenta);
        form.add(etiqueta("Importe USD (ej. 10,50):")); form.add(importe);
        form.add(etiqueta("")); form.add(pagar);
        JTextArea comprobante = texto();
        JLabel estado = estado();
        final Mashup.Comercio[] elegido = {null};
        abrir.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new FileNameExtensionFilter("Imágenes", "png", "jpg", "jpeg", "gif", "bmp"));
            if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try {
                qr.setText(leerQr(fc.getSelectedFile()));
                consultar.doClick();
            } catch (Exception x) {
                mensaje(estado, false, x.getMessage());
            }
        });
        consultar.addActionListener(e -> fondo(estado, () -> servicio.consultarQR(qr.getText()), c -> {
            elegido[0] = c.exito ? c : null;
            comercio.setText(c.exito ? c.nombre + "  (RUC " + c.ruc + ", cuenta " + c.cuenta + ")" : "—");
            mensaje(estado, c.exito, c.exito ? "Comercio verificado." : c.mensaje);
        }));
        pagar.addActionListener(e -> {
            if (elegido[0] == null) { mensaje(estado, false, "Primero consulte un QR válido."); return; }
            final double imp;
            try {
                imp = MashupApis.leerImporte(importe.getText());
            } catch (IllegalArgumentException x) {
                mensaje(estado, false, x.getMessage());
                return;
            }
            final String texto = String.format(Locale.ROOT, "%.2f", imp), origen = cuenta.getText().trim();
            final Mashup.Comercio c = elegido[0];
            if (JOptionPane.showConfirmDialog(this, "¿Pagar " + texto + " USD a " + c.nombre + " desde la cuenta " + origen + "?",
                    "Confirmar pago", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            enviarPago(estado, comprobante, origen, c, texto, MashupApis.nuevaClave());
        });
        p.add(form, BorderLayout.NORTH);
        p.add(desplazable(comprobante), BorderLayout.CENTER);
        p.add(estado, BorderLayout.SOUTH);
        return p;
    }

    /** Un fallo de red ofrece reintentar con la misma clave: el servidor no cobra dos veces. */
    private void enviarPago(JLabel estado, JTextArea comprobante, String origen, Mashup.Comercio c, String importe, String clave) {
        new SwingWorker<Mashup.Resultado, Void>() {
            @Override protected Mashup.Resultado doInBackground() throws Exception { return servicio.pagar(origen, c.contenidoQr, importe, clave); }
            @Override protected void done() {
                try {
                    Mashup.Resultado r = get();
                    mensaje(estado, r.exito, r.mensaje);
                    if (r.exito) {
                        comprobante.setText("COMPROBANTE DE PAGO QR\n\nReferencia : " + r.referencia + "\nComercio   : " + c.nombre
                                + "\nCuenta     : " + origen + "\nImporte    : " + importe + " USD"
                                + String.format(Locale.ROOT, "\nSaldo nuevo: %,.2f", r.saldo));
                    }
                } catch (Exception e) {
                    if (JOptionPane.showConfirmDialog(VentanaMashup.this, "Sin respuesta del servidor. ¿Reintentar el mismo pago?\nNo se cobrará dos veces.",
                            "Reintentar", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                        enviarPago(estado, comprobante, origen, c, importe, clave);
                    } else {
                        mensaje(estado, false, "Pago no confirmado: revise el historial antes de volver a pagar.");
                    }
                }
            }
        }.execute();
        mensaje(estado, true, "Procesando el pago…");
    }

    // ── Historial y reverso ───────────────────────────────────────────────────────────────────────────

    private JComponent historial() {
        JPanel p = panel(new BorderLayout(8, 8));
        JPanel arriba = panel(new FlowLayout(FlowLayout.LEFT));
        JTextField cuenta = campo(10);
        JButton buscar = boton("Buscar"), reversar = boton("Reversar el seleccionado");
        arriba.add(etiqueta("Cuenta (cliente o comercio):"));
        arriba.add(cuenta);
        arriba.add(buscar);
        arriba.add(reversar);
        DefaultTableModel m = modelo("Referencia", "Fecha", "Cuenta origen", "Comercio", "Importe", "Estado");
        JTable t = tabla(m);
        JLabel estado = estado();
        Runnable cargar = () -> fondo(estado, () -> servicio.historial(cuenta.getText().trim()), lista -> {
            m.setRowCount(0);
            for (Mashup.Pago x : lista) {
                m.addRow(new Object[]{x.referencia, x.fecha.replace('T', ' '), x.cuentaOrigen, x.comercio, String.format(Locale.ROOT, "%,.2f", x.importe), x.estado});
            }
            if (lista.isEmpty()) mensaje(estado, false, "No hay pagos QR de esa cuenta.");
        });
        buscar.addActionListener(e -> cargar.run());
        reversar.addActionListener(e -> {
            int fila = t.getSelectedRow();
            if (fila < 0) { mensaje(estado, false, "Seleccione un pago."); return; }
            String ref = (String) m.getValueAt(fila, 0);
            JTextField usu = campo(12);
            usu.setText(usuario);
            JPasswordField clave = new JPasswordField(12);
            JPanel pedir = new JPanel(new GridLayout(0, 1, 4, 4));
            pedir.add(new JLabel("Reversar " + ref + ". Empleado que autoriza:"));
            pedir.add(usu);
            pedir.add(new JLabel("Clave:"));
            pedir.add(clave);
            if (JOptionPane.showConfirmDialog(this, pedir, "Autorizar reverso", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            String u = usu.getText().trim(), k = new String(clave.getPassword());
            fondo(estado, () -> servicio.reversar(ref, u, k), r -> {
                mensaje(estado, r.exito, r.mensaje);
                if (r.exito) cargar.run();
            });
        });
        p.add(arriba, BorderLayout.NORTH);
        p.add(desplazable(t), BorderLayout.CENTER);
        p.add(estado, BorderLayout.SOUTH);
        return p;
    }

    // ── Comercios ─────────────────────────────────────────────────────────────────────────────────────

    static BufferedImage imagenQr(String contenido, int lado) throws Exception {
        return MatrixToImageWriter.toBufferedImage(new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, lado, lado));
    }

    private JComponent comercios() {
        JPanel p = panel(new BorderLayout(8, 8));
        DefaultTableModel m = modelo("Comercio", "RUC", "Cuenta", "Contenido del QR");
        JTable t = tabla(m);
        JLabel imagen = new JLabel("Seleccione un comercio", JLabel.CENTER);
        imagen.setForeground(TEXTO);
        imagen.setPreferredSize(new Dimension(260, 260));
        JButton actualizar = boton("Actualizar"), guardar = boton("Guardar QR como PNG…"), registrar = boton("Registrar comercio");
        JTextField nombre = campo(16), ruc = campo(13), cuenta = campo(8);
        JLabel estado = estado();
        final List<Mashup.Comercio> lista = new ArrayList<>();
        Runnable cargar = () -> fondo(estado, servicio::comercios, l -> {
            lista.clear();
            lista.addAll(l);
            m.setRowCount(0);
            for (Mashup.Comercio c : l) m.addRow(new Object[]{c.nombre, c.ruc, c.cuenta, c.contenidoQr});
        });
        t.getSelectionModel().addListSelectionListener(e -> {
            int f = t.getSelectedRow();
            if (f < 0 || e.getValueIsAdjusting()) return;
            try {
                imagen.setText("");
                imagen.setIcon(new ImageIcon(imagenQr(lista.get(f).contenidoQr, 250)));
            } catch (Exception x) {
                imagen.setText("No se pudo dibujar el QR");
            }
        });
        guardar.addActionListener(e -> {
            int f = t.getSelectedRow();
            if (f < 0) { mensaje(estado, false, "Seleccione un comercio."); return; }
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new File("qr-" + lista.get(f).cuenta + ".png"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try {
                ImageIO.write(imagenQr(lista.get(f).contenidoQr, 400), "png", fc.getSelectedFile());
                mensaje(estado, true, "QR guardado en " + fc.getSelectedFile());
            } catch (Exception x) {
                mensaje(estado, false, "No se pudo guardar: " + x.getMessage());
            }
        });
        registrar.addActionListener(e -> fondo(estado, () -> servicio.registrarComercio(nombre.getText(), ruc.getText(), cuenta.getText().trim()), c -> {
            mensaje(estado, c.exito, c.exito ? "Comercio registrado. QR: " + c.contenidoQr : c.mensaje);
            if (c.exito) cargar.run();
        }));
        actualizar.addActionListener(e -> cargar.run());
        JPanel botones = panel(new FlowLayout(FlowLayout.LEFT));
        botones.add(actualizar);
        botones.add(guardar);
        JPanel nuevo = panel(new FlowLayout(FlowLayout.LEFT));
        nuevo.add(etiqueta("Nuevo comercio:  nombre")); nuevo.add(nombre);
        nuevo.add(etiqueta("RUC")); nuevo.add(ruc);
        nuevo.add(etiqueta("Cuenta")); nuevo.add(cuenta);
        nuevo.add(registrar);
        // En dos filas fijas: un FlowLayout que salta de linea queda cortado
        JPanel alta = panel(new GridLayout(0, 1));
        alta.setBorder(null);
        alta.add(botones);
        alta.add(nuevo);
        JPanel qr = panel(new BorderLayout());
        qr.add(imagen, BorderLayout.CENTER);
        p.add(alta, BorderLayout.NORTH);
        p.add(desplazable(t), BorderLayout.CENTER);
        p.add(qr, BorderLayout.EAST);
        p.add(estado, BorderLayout.SOUTH);
        cargar.run();
        return p;
    }

    // ── Agencias y rutas ──────────────────────────────────────────────────────────────────────────────

    private JComponent agencias() {
        JPanel p = panel(new BorderLayout(8, 8));
        JPanel arriba = panel(new FlowLayout(FlowLayout.LEFT));
        JTextField lat = campo(9), lon = campo(9);
        lat.setText("-0,2105");
        lon.setText("-78,4910");
        JButton ordenar = boton("Ordenar por cercanía"), ruta = boton("Ver ruta"), mapa = boton("Ver mapa");
        arriba.add(etiqueta("Mi ubicación  lat:")); arriba.add(lat);
        arriba.add(etiqueta("lon:")); arriba.add(lon);
        final javax.swing.JComboBox<String> tipoRuta = new javax.swing.JComboBox<>(new String[]{"Más rápida", "Normal", "Más corta"});
        tipoRuta.setFont(LETRA);
        arriba.add(ordenar); arriba.add(tipoRuta); arriba.add(ruta); arriba.add(mapa);
        DefaultTableModel m = modelo("Agencia", "Km", "Dirección", "Horario", "Teléfono");
        JTable t = tabla(m);
        JTextArea pasos = texto();
        pasos.setRows(10);
        JLabel estado = estado();
        final List<Mashup.Agencia> lista = new ArrayList<>();
        final double[] origen = new double[2];
        Runnable cargar = () -> {
            try {
                origen[0] = Double.parseDouble(lat.getText().trim().replace(',', '.'));
                origen[1] = Double.parseDouble(lon.getText().trim().replace(',', '.'));
            } catch (NumberFormatException x) {
                mensaje(estado, false, "Coordenadas inválidas.");
                return;
            }
            fondo(estado, servicio::agencias, l -> {
                lista.clear();
                lista.addAll(l);
                Collections.sort(lista, (a, b) -> Double.compare(MashupApis.haversineKm(origen[0], origen[1], a.latitud, a.longitud),
                        MashupApis.haversineKm(origen[0], origen[1], b.latitud, b.longitud)));
                m.setRowCount(0);
                for (Mashup.Agencia a : lista) {
                    m.addRow(new Object[]{a.nombre, String.format(Locale.ROOT, "%.1f", MashupApis.haversineKm(origen[0], origen[1], a.latitud, a.longitud)),
                        a.direccion, a.horario, a.telefono});
                }
            });
        };
        ordenar.addActionListener(e -> cargar.run());
        ruta.addActionListener(e -> {
            int f = t.getSelectedRow();
            if (f < 0) { mensaje(estado, false, "Seleccione una agencia."); return; }
            Mashup.Agencia a = lista.get(f);
            String tipo = (String) tipoRuta.getSelectedItem();
            fondo(estado, () -> MashupApis.rutas(origen[0], origen[1], a.latitud, a.longitud), rutas -> {
                MashupApis.Ruta primera = rutas.values().iterator().next();
                StringBuilder b = new StringBuilder("Ruta a " + a.nombre + "\n");
                if (!primera.exacta) {
                    b.append(String.format(Locale.ROOT, "El servicio de rutas no respondió. Distancia en línea recta: %.1f km", primera.distanciaKm));
                } else {
                    for (java.util.Map.Entry<String, MashupApis.Ruta> x : rutas.entrySet()) {
                        b.append(String.format(Locale.ROOT, "%s %-11s %6.1f km · %.0f min en auto\n", x.getKey().equals(tipo) ? "►" : " ",
                                x.getKey(), x.getValue().distanciaKm, x.getValue().minutos));
                    }
                    MashupApis.Ruta r = rutas.get(tipo);
                    if (r == null) b.append("\nNo se pudo calcular la ruta ").append(tipo.toLowerCase()).append("; intente de nuevo.");
                    else for (int i = 0; i < r.pasos.size(); i++) b.append(i == 0 ? "\n" : "").append(i + 1).append(". ").append(r.pasos.get(i)).append('\n');
                }
                pasos.setText(b.toString());
                pasos.setCaretPosition(0);
            });
        });
        tipoRuta.addActionListener(e -> { if (t.getSelectedRow() >= 0) ruta.doClick(); });
        mapa.addActionListener(e -> {
            int f = t.getSelectedRow();
            try {
                abrirMapa(servicio.nodo(), lista, origen[0], origen[1], f < 0 ? null : lista.get(f).codigo);
            } catch (Exception x) {
                mensaje(estado, false, "No se pudo abrir el mapa: " + x.getMessage());
            }
        });
        p.add(arriba, BorderLayout.NORTH);
        p.add(desplazable(t), BorderLayout.CENTER);
        JPanel abajo = panel(new BorderLayout());
        abajo.add(desplazable(pasos), BorderLayout.CENTER);
        abajo.add(estado, BorderLayout.SOUTH);
        p.add(abajo, BorderLayout.SOUTH);
        cargar.run();
        return p;
    }

    /**
     * Sirve mapa.html con los datos dentro desde 127.0.0.1 y lo abre en el navegador. No como archivo local:
     * OpenStreetMap bloquea las teselas si la pagina no envia Referer. El servidor se apaga a los 2 minutos.
     */
    static void abrirMapa(String nodo, List<Mashup.Agencia> agencias, double lat, double lon, String codigo) throws Exception {
        String html;
        try (InputStream in = VentanaMashup.class.getResourceAsStream("mapa.html");
                Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            html = s.next();
        }
        String datos = "<script>window.NODO='" + nodo + "';window.AGENCIAS=" + Mashup.json(agencias) + String.format(Locale.ROOT, ";window.ORIGEN=[%.6f,%.6f];", lat, lon)
                + (codigo == null ? "" : "window.RUTA='" + codigo.replaceAll("[^A-Za-z0-9]", "") + "';") + "</script>\n";
        html = html.replace("<script src=\"https://unpkg.com/leaflet", datos + "<script src=\"https://unpkg.com/leaflet");
        final byte[] pagina = html.getBytes(StandardCharsets.UTF_8);
        final HttpServer servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            x.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            x.sendResponseHeaders(200, pagina.length);
            try (OutputStream out = x.getResponseBody()) {
                out.write(pagina);
            }
        });
        servidor.start();
        new java.util.Timer(true).schedule(new java.util.TimerTask() {
            @Override public void run() { servidor.stop(0); }
        }, 120_000);
        Desktop.getDesktop().browse(java.net.URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/mapa.html"));
    }
}
