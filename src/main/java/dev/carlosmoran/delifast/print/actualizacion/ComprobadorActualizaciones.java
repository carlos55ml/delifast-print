package dev.carlosmoran.delifast.print.actualizacion;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import dev.carlosmoran.delifast.print.api.ApiException;
import dev.carlosmoran.delifast.print.api.ClienteApi;
import dev.carlosmoran.delifast.print.api.Modelos.ActualizacionAgente;
import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;
import dev.carlosmoran.delifast.print.app.Sistema;

/**
 * Pregunta al backend ({@code GET /agente/actualizacion}) al arrancar y cada 24 h si hay versión nueva.
 * Si la hay, avisa (bandeja) y, cuando el usuario acepta, descarga el instalador y lo lanza:
 * en Windows el .msi se instala con {@code msiexec /passive} (solo barra de progreso) y después se vuelve a
 * abrir el programa; en
 * Linux se abre la descarga (instalar un .deb pide contraseña de administrador).
 */
public class ComprobadorActualizaciones implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ComprobadorActualizaciones.class.getName());

    private final ClienteApi api;
    private final String version;
    private final Consumer<ActualizacionAgente> alHaberNueva;
    private final ScheduledExecutorService programador = Executors.newSingleThreadScheduledExecutor(
            Thread.ofVirtual().name("actualizaciones").factory());
    private volatile ActualizacionAgente pendiente;

    public ComprobadorActualizaciones(ClienteApi api, String version, Consumer<ActualizacionAgente> alHaberNueva) {
        this.api = api;
        this.version = version;
        this.alHaberNueva = alHaberNueva;
    }

    public void iniciar() {
        programador.scheduleAtFixedRate(this::comprobar, 20, TimeUnit.HOURS.toSeconds(24), TimeUnit.SECONDS);
    }

    public ActualizacionAgente pendiente() {
        return pendiente;
    }

    void comprobar() {
        try {
            ActualizacionAgente respuesta = api.comprobarActualizacion(version, Sistema.sistemaOperativo());
            if (respuesta != null && respuesta.actualizar() && respuesta.url() != null) {
                boolean nueva = pendiente == null || !pendiente.ultimaVersion().equals(respuesta.ultimaVersion());
                pendiente = respuesta;
                if (nueva) {
                    alHaberNueva.accept(respuesta);
                }
            }
        } catch (ApiException | IllegalArgumentException e) {
            LOG.log(Level.FINE, "No se pudo comprobar si hay actualizaciones", e);
        }
    }

    /**
     * Descarga e instala la versión pendiente. En Windows devuelve {@code true} si el instalador se lanzó
     * (el programa debe cerrarse para que se pueda reemplazar).
     */
    public boolean instalar(Consumer<String> abrirEnNavegador) {
        ActualizacionAgente actualizacion = pendiente;
        if (actualizacion == null) {
            return false;
        }
        if (Sistema.sistemaOperativo() != SistemaOperativo.WINDOWS || !actualizacion.url().endsWith(".msi")) {
            abrirEnNavegador.accept(actualizacion.url());
            return false;
        }
        try {
            Path msi = Files.createTempFile("DeliFastPrint-" + actualizacion.ultimaVersion() + "-", ".msi");
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15)).build();
            HttpResponse<InputStream> respuesta = http.send(HttpRequest.newBuilder(URI.create(actualizacion.url()))
                    .timeout(Duration.ofMinutes(5)).build(), HttpResponse.BodyHandlers.ofInputStream());
            if (respuesta.statusCode() != 200) {
                throw new IOException("Descarga fallida: " + respuesta.statusCode());
            }
            try (InputStream cuerpo = respuesta.body()) {
                Files.copy(cuerpo, msi, StandardCopyOption.REPLACE_EXISTING);
            }
            // /passive: barra de progreso sin preguntas. Al terminar se vuelve a abrir el programa instalado.
            String programa = System.getProperty("jpackage.app-path");
            String orden = "msiexec /i \"" + msi + "\" /passive /norestart"
                    + (programa != null ? " && start \"\" \"" + programa + "\" --oculto" : "");
            new ProcessBuilder("cmd", "/c", orden).start();
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "No se pudo instalar la actualización; se abre la descarga", e);
            abrirEnNavegador.accept(actualizacion.url());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void close() {
        programador.shutdownNow();
    }
}
