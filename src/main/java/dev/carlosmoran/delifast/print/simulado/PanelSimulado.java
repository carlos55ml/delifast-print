package dev.carlosmoran.delifast.print.simulado;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;

import dev.carlosmoran.delifast.print.api.Modelos.TipoTicket;

/**
 * Mini panel HTML del backend simulado: hace de N16 (vincular), N17/N18 (configurar impresoras) y del
 * botón "Aceptar pedido". Solo para desarrollo y demostraciones.
 */
final class PanelSimulado {

    private PanelSimulado() {
    }

    static void atender(ServidorSimulado s, HttpExchange x, String metodo, String ruta) throws IOException {
        if (metodo.equals("POST")) {
            Map<String, String> form = ServidorSimulado.query(new String(x.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            String aviso = switch (ruta) {
                case "/simulado/confirmar" -> s.confirmar(form.getOrDefault("codigo", ""), form.get("nombre"))
                        ? "Ordenador vinculado." : "Código no válido o caducado.";
                case "/simulado/configurar" -> {
                    String tipo = form.getOrDefault("tipo", "");
                    s.configurar(Long.parseLong(form.get("id")), form.get("nombre"),
                            tipo.isEmpty() ? null : TipoTicket.valueOf(tipo),
                            Integer.parseInt(form.getOrDefault("ancho", "80")),
                            Integer.parseInt(form.getOrDefault("copias", "1")), form.containsKey("activa"),
                            form.getOrDefault("categorias", "").isBlank() ? List.of()
                                    : Arrays.stream(form.get("categorias").split(",")).map(String::strip).toList());
                    yield "Impresora guardada.";
                }
                case "/simulado/prueba" -> "Prueba enviada (trabajo " + s.imprimirPrueba(Long.parseLong(form.get("id")))
                        + ").";
                case "/simulado/pedido" -> {
                    List<Long> creados = s.aceptarPedidoDeEjemplo();
                    yield creados.isEmpty() ? "No hay impresoras activas y configuradas: el pedido se acepta sin tickets."
                            : "Pedido aceptado: " + creados.size() + " ticket(s).";
                }
                case "/simulado/revocar" -> {
                    s.revocarTodo();
                    yield "Ordenador quitado: DeliFast Print volverá a la pantalla de vincular.";
                }
                case "/simulado/version" -> {
                    s.publicarVersion(form.getOrDefault("version", "1.0.0"));
                    yield "Versión publicada.";
                }
                default -> "Acción desconocida.";
            };
            x.getResponseHeaders().set("Location", "/?aviso=" + java.net.URLEncoder.encode(aviso, StandardCharsets.UTF_8));
            x.sendResponseHeaders(303, -1);
            return;
        }
        Map<String, String> query = ServidorSimulado.query(x.getRequestURI().getRawQuery());
        html(x, pagina(s, query.getOrDefault("vincular", ""), query.get("aviso")));
    }

    private static String pagina(ServidorSimulado s, String codigo, String aviso) {
        StringBuilder filas = new StringBuilder();
        for (ServidorSimulado.ImpresoraSimulada i : s.impresoras()) {
            filas.append("""
                    <form method="post" action="/simulado/configurar" class="tarjeta">
                      <input type="hidden" name="id" value="%d">
                      <b>%s</b> <small>%s</small><br>
                      Nombre <input name="nombre" value="%s">
                      Tipo <select name="tipo"><option value="">Sin configurar</option>
                        <option %s>COMPLETO</option><option value="COCINA" %s>PARCIAL</option></select>
                      Papel <select name="ancho"><option %s>80</option><option %s>58</option></select>
                      Copias <input name="copias" type="number" min="1" max="3" value="%d" style="width:3em">
                      Categorías del parcial <input name="categorias" value="%s" placeholder="Hamburguesas, Bocadillos">
                      <label><input type="checkbox" name="activa" %s> Activa</label>
                      <button>Guardar</button>
                      <button formaction="/simulado/prueba">Imprimir prueba</button>
                    </form>
                    """.formatted(i.id, esc(i.nombre), esc(i.clave), esc(i.nombre),
                    i.tipoTicket == TipoTicket.COMPLETO ? "selected" : "", i.tipoTicket == TipoTicket.COCINA ? "selected" : "",
                    i.anchoPapel == 80 ? "selected" : "", i.anchoPapel == 58 ? "selected" : "", i.copias,
                    esc(String.join(", ", i.categorias)), i.activa ? "checked" : ""));
        }
        StringBuilder trabajos = new StringBuilder();
        for (ServidorSimulado.TrabajoSimulado t : s.trabajos().reversed()) {
            trabajos.append("<li>#%d · %s · impresora %d · <b>%s</b> %s</li>".formatted(t.trabajo.id(),
                    t.trabajo.tipoTicket(), t.trabajo.impresoraId(), t.estado, t.error == null ? "" : esc(t.error)));
        }
        return """
                <!doctype html><html lang="es"><head><meta charset="utf-8"><title>DeliFast · panel simulado</title>
                <style>body{font-family:system-ui,sans-serif;max-width:860px;margin:2em auto;color:#1e1e1e}
                h1{color:#d63031}.tarjeta{background:#f7f7f7;border-radius:12px;padding:12px;margin:8px 0}
                button{background:#d63031;color:#fff;border:0;border-radius:8px;padding:6px 12px;cursor:pointer}
                .aviso{background:#e5f5eb;color:#237a46;padding:8px 12px;border-radius:8px}</style></head><body>
                <h1>DeliFast · panel simulado</h1>
                <p>Hace de Configuración › Impresoras del panel real para probar DeliFast Print sin el backend.</p>
                %s
                <h2>Vincular ordenador (N16)</h2>
                <form method="post" action="/simulado/confirmar" class="tarjeta">
                  Código <input name="codigo" value="%s" placeholder="ABCD-2345">
                  Nombre del ordenador <input name="nombre" value="PC Mostrador">
                  <button>Vincular</button>
                </form>
                <h2>Impresoras (N17/N18)</h2>
                %s
                <h2>Pedidos</h2>
                <form method="post" action="/simulado/pedido"><button>Aceptar un pedido de ejemplo</button></form>
                <ul>%s</ul>
                <h2>Otros</h2>
                <form method="post" action="/simulado/revocar" style="display:inline"><button>Quitar el ordenador</button></form>
                <form method="post" action="/simulado/version" style="display:inline">
                  <input name="version" value="1.1.0" style="width:5em"><button>Publicar versión</button></form>
                <p><a href="/">Recargar</a></p>
                </body></html>
                """.formatted(aviso == null ? "" : "<p class=\"aviso\">" + esc(aviso) + "</p>", esc(codigo),
                filas.isEmpty() ? "<p>Aún no hay impresoras (vincula primero el ordenador).</p>" : filas,
                trabajos);
    }

    private static String esc(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static void html(HttpExchange x, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        x.sendResponseHeaders(200, bytes.length);
        try (OutputStream salida = x.getResponseBody()) {
            salida.write(bytes);
        }
    }
}
