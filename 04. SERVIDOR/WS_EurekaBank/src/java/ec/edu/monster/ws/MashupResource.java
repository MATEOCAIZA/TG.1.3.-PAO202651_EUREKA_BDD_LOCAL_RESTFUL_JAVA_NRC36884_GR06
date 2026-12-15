package ec.edu.monster.ws;

import com.google.gson.Gson;
import ec.edu.monster.modelo.Comercio;
import ec.edu.monster.modelo.ResultadoPago;
import ec.edu.monster.servicio.MashupService;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ws.rs.Consumes;
import javax.ws.rs.FormParam;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Datos del mashup: agencias, comercios y pagos con QR (base /webresources/mashup).
 * La conversión de monedas, el mapa y las rutas los resuelve cada cliente con APIs externas.
 * Errores de negocio: 400 (404 si el QR no existe) con {"exito":false,"mensaje":...}.
 */
@Path("mashup")
@Produces(MediaType.APPLICATION_JSON + ";charset=UTF-8")
public class MashupResource {

    private static final Logger LOG = Logger.getLogger(MashupResource.class.getName());
    private static final Gson GSON = new Gson();
    private final MashupService mashup = new MashupService("WS_REST_JAVA");

    private static Response json(Response.Status estado, Object cuerpo) {
        return Response.status(estado).entity(GSON.toJson(cuerpo)).build();
    }

    private static Response ejecutar(String operacion, Callable<Response> accion) {
        try {
            return accion.call();
        } catch (Exception e) {
            LOG.log(Level.SEVERE, operacion, e);
            return json(Response.Status.INTERNAL_SERVER_ERROR,
                    Collections.singletonMap("mensaje", "Error interno del servidor"));
        }
    }

    @GET
    @Path("agencias")
    public Response agencias() {
        return ejecutar("agencias", () -> json(Response.Status.OK, mashup.listarAgencias()));
    }

    @GET
    @Path("qr")
    public Response consultarQR(@QueryParam("contenido") String contenido) {
        return ejecutar("qr", () -> {
            Comercio c = mashup.consultarQR(contenido);
            return json(c.isExito() ? Response.Status.OK : Response.Status.NOT_FOUND, c);
        });
    }

    @POST
    @Path("pagos")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response pagar(@FormParam("cuentaOrigen") String cuentaOrigen, @FormParam("contenido") String contenido,
            @FormParam("importe") String importe, @FormParam("claveIdempotencia") String clave) {
        return ejecutar("pagos", () -> {
            ResultadoPago r = mashup.pagarQR(cuentaOrigen, contenido, importe, clave);
            return json(r.isExito() ? Response.Status.OK : Response.Status.BAD_REQUEST, r);
        });
    }

    @GET
    @Path("pagos/{cuenta}")
    public Response historial(@PathParam("cuenta") String cuenta) {
        return ejecutar("historial", () -> json(Response.Status.OK, mashup.historialPagos(cuenta)));
    }

    @POST
    @Path("pagos/{referencia}/reverso")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response reversar(@PathParam("referencia") String referencia, @FormParam("usuario") String usuario,
            @FormParam("clave") String clave) {
        return ejecutar("reverso", () -> {
            ResultadoPago r = mashup.reversarPago(referencia, usuario, clave);
            return json(r.isExito() ? Response.Status.OK : Response.Status.BAD_REQUEST, r);
        });
    }

    @GET
    @Path("comercios")
    public Response comercios() {
        return ejecutar("comercios", () -> json(Response.Status.OK, mashup.listarComercios()));
    }

    @POST
    @Path("comercios")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    public Response registrarComercio(@FormParam("nombre") String nombre, @FormParam("ruc") String ruc,
            @FormParam("cuentaReceptora") String cuenta) {
        return ejecutar("alta comercio", () -> {
            Comercio c = mashup.registrarComercio(nombre, ruc, cuenta);
            return json(c.isExito() ? Response.Status.OK : Response.Status.BAD_REQUEST, c);
        });
    }

    @GET
    @Path("moneda/{cuenta}")
    public Response moneda(@PathParam("cuenta") String cuenta) {
        return ejecutar("moneda", () -> json(Response.Status.OK,
                Collections.singletonMap("moneda", mashup.monedaCuenta(cuenta))));
    }
}
