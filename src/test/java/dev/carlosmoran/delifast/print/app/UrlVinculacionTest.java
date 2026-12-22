package dev.carlosmoran.delifast.print.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.carlosmoran.delifast.print.api.Modelos.Vinculacion;
import dev.carlosmoran.delifast.print.config.AlmacenConfiguracion;
import dev.carlosmoran.delifast.print.config.Configuracion;

class UrlVinculacionTest {

    @TempDir
    Path carpeta;

    private Agente agente(String api) {
        Configuracion config = new Configuracion();
        config.apiUrl = api;
        return new Agente(new AlmacenConfiguracion(carpeta), config);
    }

    private static Vinculacion con(String url) {
        return new Vinculacion("W8GY-6CVX", "clave", OffsetDateTime.now(), 3, url);
    }

    @Test
    void localhostConLaApiRealSeCambiaPorElPanel() {
        Vinculacion v = agente("https://api.delifast.es")
                .conUrlDelPanel(con("http://localhost:3000/negocio/configuracion/impresoras?vincular=W8GY-6CVX"));

        assertThat(v.urlVinculacion())
                .isEqualTo("https://app.delifast.es/negocio/configuracion/impresoras?vincular=W8GY-6CVX");
    }

    @Test
    void unaUrlBuenaNoSeToca() {
        String buena = "https://app.delifast.es/negocio/configuracion/impresoras?vincular=W8GY-6CVX";
        assertThat(agente("https://api.delifast.es").conUrlDelPanel(con(buena)).urlVinculacion()).isEqualTo(buena);
    }

    @Test
    void enDesarrolloLocalhostSeRespeta() {
        String local = "http://localhost:3000/negocio/configuracion/impresoras?vincular=W8GY-6CVX";
        assertThat(agente("http://localhost:8080").conUrlDelPanel(con(local)).urlVinculacion()).isEqualTo(local);
    }
}
