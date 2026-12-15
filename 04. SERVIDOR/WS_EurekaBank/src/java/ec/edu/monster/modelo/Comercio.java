package ec.edu.monster.modelo;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;

/** Establecimiento que cobra con QR. exito/mensaje indican si la consulta o el alta se pudo hacer. */
@XmlAccessorType(XmlAccessType.FIELD)
public class Comercio {
    private boolean exito;
    private String mensaje = "";
    private long id;
    private String nombre, ruc, cuentaReceptora, contenidoQr;

    public Comercio() {
    }

    public Comercio(long id, String nombre, String ruc, String cuentaReceptora, String contenidoQr) {
        this.exito = true; this.id = id; this.nombre = nombre; this.ruc = ruc;
        this.cuentaReceptora = cuentaReceptora; this.contenidoQr = contenidoQr;
    }

    public static Comercio error(String mensaje) {
        Comercio c = new Comercio();
        c.mensaje = mensaje;
        return c;
    }

    public boolean isExito() { return exito; }
}
