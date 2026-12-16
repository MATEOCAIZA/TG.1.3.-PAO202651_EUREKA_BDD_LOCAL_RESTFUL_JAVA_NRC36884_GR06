<%@ page contentType="text/html;charset=UTF-8" language="java" import="ec.edu.monster.mashup.Mashup, ec.edu.monster.mashup.MashupApis, java.util.List" %>
<%!
    static String h(Object o) {
        return o == null ? "" : o.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
%>
<%!
    static String opciones(String elegida) {
        StringBuilder b = new StringBuilder();
        for (String d : MashupApis.DIVISAS) {
            String c = d.substring(0, 3);
            b.append("<option value=\"").append(c).append(c.equals(elegida) ? "\" selected>" : "\">").append(h(d)).append("</option>");
        }
        return b.toString();
    }
%>
<%
    String p = (String) request.getAttribute("p");
    String nodo = (String) request.getAttribute("nodo");
    String color = String.format("#%06x", Mashup.color(nodo.isEmpty() ? "SOAP · JAVA" : nodo));
    String csrf = h(session.getAttribute("csrf"));
    String[][] menu = {{"conversion", "Conversión"}, {"pagar", "Pagar QR"}, {"historial", "Historial"}, {"comercios", "Comercios"}, {"agencias", "Agencias"}};
%>
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>[<%= h(nodo) %>] EurekaBank · Mashup</title>
<style>
  * { box-sizing:border-box; }
  body { margin:0; background:#151420; color:#eaf7fb; font-family:'Segoe UI', sans-serif; }
  header { height:150px; background:#151420 url('images/sulley-banner.jpg') center 32%/cover; border-bottom:5px solid <%= color %>; display:flex; align-items:flex-end; justify-content:space-between; padding:10px 20px; flex-wrap:wrap; }
  header b { font-size:22px; letter-spacing:2px; text-shadow:0 2px 8px #000; }
  .nodo { font-family:Consolas, monospace; font-weight:700; font-size:20px; color:<%= color %>; background:rgba(21,20,32,.9); border:2px solid <%= color %>; border-radius:6px; padding:4px 12px; }
  nav { display:flex; flex-wrap:wrap; gap:6px; padding:10px 20px; background:#142c55; }
  nav a { color:#71d8e7; text-decoration:none; padding:6px 14px; border:1px solid #5b4fc4; border-radius:5px; }
  nav a.activa { background:#5b4fc4; color:#fff; }
  main { max-width:1000px; margin:0 auto; padding:18px; }
  .caja { background:#142c55; border:1px solid #5b4fc4; border-radius:8px; padding:14px; margin-bottom:14px; overflow-x:auto; }
  h2 { color:#71d8e7; margin:0 0 10px; font-size:19px; }
  input, textarea, select { background:#1d203b; color:#71d8e7; border:1px solid #5b4fc4; border-radius:4px; padding:7px; font-family:Consolas, monospace; max-width:100%; }
  textarea { width:100%; }
  button { background:#4092b9; color:#fff; border:1px solid #71d8e7; border-radius:5px; padding:7px 16px; font-weight:700; cursor:pointer; margin:4px 4px 4px 0; }
  table { width:100%; border-collapse:collapse; font-size:14px; }
  th, td { border-bottom:1px solid #5b4fc4; padding:7px; text-align:left; }
  th { color:#71d8e7; }
  .ok { color:#71d8e7; font-weight:700; } .error { color:#ff6b7d; font-weight:700; } .nota { color:#9fc3d6; font-size:12px; }
  iframe { width:100%; height:560px; border:1px solid #5b4fc4; border-radius:8px; }
  .qr { background:#fff; padding:8px; display:inline-block; }
</style>
</head>
<body>
<header><b>EUREKABANK · MONSTER</b><span class="nodo">■ <%= h(nodo) %></span></header>
<nav>
  <a href="menu.jsp">← Menú</a>
<% for (String[] m : menu) { %>
  <a href="mashup?p=<%= m[0] %>" class="<%= m[0].equals(p) ? "activa" : "" %>"><%= m[1] %></a>
<% } %>
</nav>
<main>
<% if (request.getAttribute("ok") != null) { %><p class="ok">■ <%= h(request.getAttribute("ok")) %></p><% } %>
<% if (request.getAttribute("error") != null) { %><p class="error">■ <%= h(request.getAttribute("error")) %></p><% } %>

<% if (p.equals("conversion")) { %>
  <div class="caja"><h2>Convertir un monto (Frankfurter)</h2>
    <form method="get" action="mashup"><input type="hidden" name="p" value="conversion">
      <label>Monto: <input name="monto" required maxlength="12" inputmode="decimal" placeholder="10,50" value="<%= h(request.getParameter("monto")) %>"></label>
      <label>De: <select name="de"><%= opciones(request.getParameter("de") == null ? "USD" : request.getParameter("de")) %></select></label>
      <label>A: <select name="a"><%= opciones(request.getParameter("a") == null ? "EUR" : request.getParameter("a")) %></select></label>
      <button>Convertir</button> <button type="button" onclick="var f=this.form,x=f.de.value;f.de.value=f.a.value;f.a.value=x;if(f.monto.value)f.submit()">⇄ Invertir</button></form>
    <% String[] convertido = (String[]) request.getAttribute("convertido"); if (convertido != null) { %>
    <h2><%= h(convertido[0]) %></h2><p class="nota"><%= h(convertido[1]) %> · Tasa de referencia de Frankfurter (BCE).</p><% } %>
  </div>
  <div class="caja"><h2>Convertir el saldo de una cuenta</h2>
    <form method="get" action="mashup"><input type="hidden" name="p" value="conversion">
      Cuenta: <input name="cuenta" required maxlength="10" value="<%= h(request.getParameter("cuenta")) %>"> <button>Convertir</button></form>
  </div>
  <% List<String[]> filas = (List<String[]>) request.getAttribute("filas"); if (filas != null) { %>
  <div class="caja"><h2>Saldo: <%= h(request.getAttribute("saldo")) %></h2>
    <table><tr><th>Moneda</th><th>Saldo convertido</th><th>Tasa</th></tr>
    <% for (String[] f : filas) { %><tr><td><%= h(f[0]) %></td><td><%= h(f[1]) %></td><td><%= h(f[2]) %></td></tr><% } %></table>
    <p class="nota">Tasas de referencia de Frankfurter (BCE); no son una cotización de compra o venta.</p></div>
  <% } %>

<% } else if (p.equals("pagar")) {
     Mashup.Comercio comercio = (Mashup.Comercio) request.getAttribute("comercio");
     String[][] comprobante = (String[][]) request.getAttribute("comprobante"); %>
  <% if (comprobante != null) { %>
  <div class="caja"><h2>Comprobante de pago QR</h2><table>
    <% for (String[] f : comprobante) { %><tr><th><%= h(f[0]) %></th><td><%= h(f[1]) %></td></tr><% } %></table>
    <p><a href="mashup?p=pagar" style="color:#71d8e7">Hacer otro pago</a></p></div>
  <% } else if (comercio != null) { %>
  <div class="caja"><h2>Confirmar pago a <%= h(comercio.nombre) %></h2>
    <p class="nota">RUC <%= h(comercio.ruc) %> · cuenta <%= h(comercio.cuenta) %></p>
    <form method="post" action="mashup?p=pagar" onsubmit="return confirm('¿Confirmar el pago?')">
      <input type="hidden" name="csrf" value="<%= csrf %>"><input type="hidden" name="accion" value="pagar">
      <input type="hidden" name="contenido" value="<%= h(comercio.contenidoQr) %>"><input type="hidden" name="clave" value="<%= h(request.getAttribute("clave")) %>">
      <p>Cuenta de origen: <input name="cuenta" required maxlength="10" value="<%= h(request.getParameter("cuenta")) %>"></p>
      <p>Importe USD (ej. 10,50): <input name="importe" required inputmode="decimal" value="<%= h(request.getParameter("importe")) %>"></p>
      <button>Pagar</button> <a href="mashup?p=pagar" style="color:#9fc3d6">Cancelar</a>
    </form></div>
  <% } else { %>
  <div class="caja"><h2>Leer el código QR</h2>
    <button type="button" id="camara">Usar cámara</button>
    <label>o subir imagen: <input type="file" id="archivo" accept="image/*"></label>
    <div id="lector" style="max-width:380px"></div>
    <p class="nota">La cámara solo funciona en localhost o con HTTPS.</p>
    <form method="post" action="mashup?p=pagar" id="formQr">
      <input type="hidden" name="csrf" value="<%= csrf %>"><input type="hidden" name="accion" value="consultar">
      <p>Contenido del QR:<br><textarea name="contenido" id="contenido" rows="2" required placeholder="EUREKABANK|PAY|..."></textarea></p>
      <button>Consultar comercio</button>
    </form></div>
  <script src="https://unpkg.com/html5-qrcode@2.3.8/html5-qrcode.min.js"></script>
  <script>
    function leido(texto) { document.getElementById('contenido').value = texto; document.getElementById('formQr').submit(); }
    var lector = null;
    document.getElementById('camara').onclick = function () {
      if (!window.Html5Qrcode) { alert('No se pudo cargar el lector QR (sin internet). Pegue el texto.'); return; }
      if (lector) return;
      lector = new Html5Qrcode('lector');
      lector.start({ facingMode: 'environment' }, { fps: 10, qrbox: 250 }, function (t) { lector.stop().then(function () { leido(t); }); })
        .catch(function (e) { lector = null; alert('No se pudo abrir la cámara: ' + e); });
    };
    document.getElementById('archivo').onchange = function (ev) {
      if (!ev.target.files.length || !window.Html5Qrcode) return;
      new Html5Qrcode('lector').scanFile(ev.target.files[0], false).then(leido).catch(function () { alert('No se encontró un QR en la imagen.'); });
    };
  </script>
  <% } %>

<% } else if (p.equals("historial")) { %>
  <div class="caja"><h2>Historial de pagos QR</h2>
    <form method="get" action="mashup"><input type="hidden" name="p" value="historial">
      Cuenta (cliente o comercio): <input name="cuenta" required maxlength="10" value="<%= h(request.getParameter("cuenta")) %>"> <button>Buscar</button></form>
  </div>
  <% List<Mashup.Pago> pagos = (List<Mashup.Pago>) request.getAttribute("pagos"); if (pagos != null) { %>
  <div class="caja">
    <% if (pagos.isEmpty()) { %><p>No hay pagos QR de esa cuenta.</p><% } else { %>
    <table><tr><th>Referencia</th><th>Fecha</th><th>Origen</th><th>Comercio</th><th>Importe</th><th>Estado</th><th>Reverso (empleado)</th></tr>
    <% for (Mashup.Pago x : pagos) { %>
      <tr><td><%= h(x.referencia) %></td><td><%= h(x.fecha.replace('T', ' ')) %></td><td><%= h(x.cuentaOrigen) %></td><td><%= h(x.comercio) %></td>
      <td><%= String.format("%,.2f", x.importe) %></td><td><%= h(x.estado) %></td><td>
      <% if ("COMPLETADO".equals(x.estado)) { %>
        <form method="post" action="mashup?p=historial&amp;cuenta=<%= h(request.getParameter("cuenta")) %>" onsubmit="return confirm('¿Reversar este pago?')">
          <input type="hidden" name="csrf" value="<%= csrf %>"><input type="hidden" name="accion" value="reversar">
          <input type="hidden" name="referencia" value="<%= h(x.referencia) %>">
          <input name="usuarioEmpleado" size="9" value="<%= h(session.getAttribute("usuario")) %>" required>
          <input name="claveEmpleado" type="password" size="9" placeholder="clave" required autocomplete="off">
          <button>Reversar</button></form>
      <% } %></td></tr>
    <% } %></table><% } %>
  </div>
  <% } %>

<% } else if (p.equals("comercios")) { %>
  <div class="caja"><h2>Registrar comercio</h2>
    <form method="post" action="mashup?p=comercios"><input type="hidden" name="csrf" value="<%= csrf %>"><input type="hidden" name="accion" value="registrar">
      Nombre <input name="nombre" required maxlength="120"> RUC <input name="ruc" required pattern="\d{13}" size="14">
      Cuenta <input name="cuentaReceptora" required maxlength="10" size="10"> <button>Registrar</button></form></div>
  <% List<Mashup.Comercio> comercios = (List<Mashup.Comercio>) request.getAttribute("comercios"); if (comercios != null) { %>
  <div class="caja"><table><tr><th>Comercio</th><th>RUC</th><th>Cuenta</th><th>QR para cobrar</th></tr>
    <% for (Mashup.Comercio c : comercios) { %>
    <tr><td><%= h(c.nombre) %></td><td><%= h(c.ruc) %></td><td><%= h(c.cuenta) %></td>
      <td><div class="qr" data-qr="<%= h(c.contenidoQr) %>"></div><br><span class="nota"><%= h(c.contenidoQr) %></span></td></tr>
    <% } %></table></div>
  <script src="https://unpkg.com/qrcodejs@1.0.0/qrcode.min.js"></script>
  <script>
    Array.prototype.forEach.call(document.querySelectorAll('.qr'), function (d) {
      if (window.QRCode) new QRCode(d, { text: d.getAttribute('data-qr'), width: 160, height: 160 });
    });
  </script>
  <% } %>

<% } else if (request.getAttribute("json") != null) { %>
  <iframe id="mapa" src="mapa.html?v=2" title="Mapa de agencias" allow="geolocation"></iframe>
  <script>
    document.getElementById('mapa').onload = function () {
      this.contentWindow.fijarNodo('<%= h(nodo) %>');
      this.contentWindow.cargarAgencias(<%= request.getAttribute("json") %>);
    };
  </script>
<% } %>
</main>
</body>
</html>
