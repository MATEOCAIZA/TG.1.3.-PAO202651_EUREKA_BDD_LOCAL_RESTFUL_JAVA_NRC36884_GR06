package ec.edu.monster.modelo;

import javax.xml.bind.annotation.XmlAccessType;
import javax.xml.bind.annotation.XmlAccessorType;

/** Agencia activa con su ubicación; el cliente la dibuja en el mapa y calcula la ruta. */
@XmlAccessorType(XmlAccessType.FIELD)
public class Agencia {
    private String codigo, nombre, direccion, ciudad, telefono, horario, servicios;
    private double latitud, longitud;

    public Agencia() {
    }

    public Agencia(String codigo, String nombre, String direccion, String ciudad, String telefono,
            String horario, String servicios, double latitud, double longitud) {
        this.codigo = codigo; this.nombre = nombre; this.direccion = direccion; this.ciudad = ciudad;
        this.telefono = telefono; this.horario = horario; this.servicios = servicios;
        this.latitud = latitud; this.longitud = longitud;
    }
}
