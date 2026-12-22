package dev.carlosmoran.delifast.print.api;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import dev.carlosmoran.delifast.print.api.Modelos.ActualizacionAgente;
import dev.carlosmoran.delifast.print.api.Modelos.EstadoVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraConfigurada;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;
import dev.carlosmoran.delifast.print.api.Modelos.InformeImpresoras;
import dev.carlosmoran.delifast.print.api.Modelos.ListaImpresoras;
import dev.carlosmoran.delifast.print.api.Modelos.ListaTrabajos;
import dev.carlosmoran.delifast.print.api.Modelos.ResultadoTrabajo;
import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;
import dev.carlosmoran.delifast.print.api.Modelos.SolicitudToken;
import dev.carlosmoran.delifast.print.api.Modelos.SolicitudVinculacion;
import dev.carlosmoran.delifast.print.api.Modelos.TrabajoImpresion;
import dev.carlosmoran.delifast.print.api.Modelos.Vinculacion;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente de los endpoints {@code /agente} del backend. La conexión siempre sale del ordenador del
 * negocio hacia la API, así que no hace falta abrir puertos en el router.
 */
public class ClienteApi {

    public static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private static final Duration TIEMPO_PETICION = Duration.ofSeconds(15);

    private final HttpClient http;
    private final Supplier<String> apiUrl;
    private final Supplier<String> token;
    private final String userAgent;

    /**
     * @param apiUrl  URL base de la API; se lee en cada petición por si cambia la configuración
     * @param token   token del agente; se lee en cada petición
     * @param version versión del agente, para el User-Agent
     */
    public ClienteApi(Supplier<String> apiUrl, Supplier<String> token, String version) {
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.apiUrl = apiUrl;
        this.token = token;
        this.userAgent = "DeliFastPrint/" + version;
    }

    // --- Vinculación (sin token) ---

    public Vinculacion solicitarVinculacion(SolicitudVinculacion solicitud) {
        return enviar(peticion("/agente/vinculacion", false, TIEMPO_PETICION)
                .POST(cuerpo(solicitud)), Vinculacion.class);
    }

    /** Pregunta si el dueño ya confirmó. 410: el código caducó; 404: la clave ya no vale. */
    public EstadoVinculacion consultarVinculacion(String claveDispositivo) {
        return enviar(peticion("/agente/vinculacion/token", false, TIEMPO_PETICION)
                .POST(cuerpo(new SolicitudToken(claveDispositivo))), EstadoVinculacion.class);
    }

    /** Sin token: funciona también antes de vincular. */
    public ActualizacionAgente comprobarActualizacion(String version, SistemaOperativo sistema) {
        String ruta = "/agente/actualizacion?version=" + URLEncoder.encode(version, StandardCharsets.UTF_8)
                + "&sistemaOperativo=" + sistema.name();
        return enviar(peticion(ruta, false, TIEMPO_PETICION).GET(), ActualizacionAgente.class);
    }

    // --- Con token del agente ---

    public List<ImpresoraConfigurada> informarImpresoras(String version, List<ImpresoraDetectada> impresoras) {
        ListaImpresoras respuesta = enviar(peticion("/agente/impresoras", true, TIEMPO_PETICION)
                .PUT(cuerpo(new InformeImpresoras(version, impresoras))), ListaImpresoras.class);
        return respuesta == null || respuesta.impresoras() == null ? List.of() : respuesta.impresoras();
    }

    /**
     * Long polling: el backend responde en cuanto hay trabajos (máx. 20) o, como mucho, a los
     * {@code esperaSegundos} (0..30) con una lista vacía. Cada llamada es también el latido que hace que el
     * panel vea el ordenador "Conectado".
     */
    public List<TrabajoImpresion> obtenerTrabajos(int esperaSegundos) {
        Duration limite = Duration.ofSeconds(esperaSegundos + 15L);
        ListaTrabajos respuesta = enviar(peticion("/agente/trabajos?esperar=" + esperaSegundos, true, limite).GET(),
                ListaTrabajos.class);
        return respuesta == null || respuesta.trabajos() == null ? List.of() : respuesta.trabajos();
    }

    public void enviarResultado(long trabajoId, ResultadoTrabajo resultado) {
        enviar(peticion("/agente/trabajos/" + trabajoId + "/resultado", true, TIEMPO_PETICION)
                .POST(cuerpo(resultado)), Void.class);
    }

    /**
     * Avisa de que el programa se cierra para que el panel lo enseñe desconectado al momento (si no, tarda
     * 60 s desde el último latido). Corto a propósito: se llama al salir y al apagar el ordenador.
     */
    public void desconectar() {
        enviar(peticion("/agente/desconexion", true, Duration.ofSeconds(2))
                .POST(HttpRequest.BodyPublishers.noBody()), Void.class);
    }

    // --- Internas ---

    private HttpRequest.Builder peticion(String ruta, boolean conToken, Duration limite) {
        String base = apiUrl.get();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + ruta))
                .timeout(limite)
                .header("Accept", "application/json")
                .header("User-Agent", userAgent);
        if (conToken) {
            String actual = token.get();
            if (actual == null || actual.isBlank()) {
                throw new ApiException(401, "El ordenador no está vinculado");
            }
            builder.header("Authorization", "Bearer " + actual);
        }
        return builder;
    }

    private static HttpRequest.BodyPublisher cuerpo(Object objeto) {
        return HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(objeto));
    }

    private <T> T enviar(HttpRequest.Builder builder, Class<T> tipo) {
        HttpRequest peticion = builder.header("Content-Type", "application/json").build();
        HttpResponse<byte[]> respuesta;
        try {
            respuesta = http.send(peticion, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new ApiException("No se pudo conectar con " + peticion.uri().getHost(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException("Interrumpido", e);
        }
        int estado = respuesta.statusCode();
        if (estado < 200 || estado >= 300) {
            throw new ApiException(estado, "El servidor respondió " + estado + mensajeDe(respuesta.body()));
        }
        if (tipo == Void.class || respuesta.body().length == 0) {
            return null;
        }
        try {
            return JSON.readValue(respuesta.body(), tipo);
        } catch (JacksonException e) {
            throw new ApiException(estado, "Respuesta no válida del servidor: " + e.getOriginalMessage());
        }
    }

    private static String mensajeDe(byte[] cuerpo) {
        if (cuerpo == null || cuerpo.length == 0) {
            return "";
        }
        try {
            var nodo = JSON.readTree(cuerpo);
            for (String campo : List.of("mensaje", "detail", "message", "error")) {
                if (nodo.hasNonNull(campo)) {
                    return ": " + nodo.get(campo).asString();
                }
            }
        } catch (JacksonException e) {
            // no era JSON
        }
        return "";
    }
}
