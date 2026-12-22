package dev.carlosmoran.delifast.print.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AlmacenConfiguracionTest {

    @TempDir
    Path carpeta;

    @Test
    void sinFicheroDevuelveLaConfiguracionPorDefecto() {
        Configuracion config = new AlmacenConfiguracion(carpeta).cargar();

        assertThat(config.apiUrl).isEqualTo(Configuracion.API_PRODUCCION);
        assertThat(config.estaVinculado()).isFalse();
    }

    @Test
    void guardaYLeeElToken() {
        AlmacenConfiguracion almacen = new AlmacenConfiguracion(carpeta);
        Configuracion config = new Configuracion();
        config.token = "dfp_abc";
        config.negocioNombre = "Pepe Burger";
        config.impresorasRed.add("192.168.1.50:9100");
        almacen.guardar(config);

        Configuracion leida = almacen.cargar();

        assertThat(leida.estaVinculado()).isTrue();
        assertThat(leida.token).isEqualTo("dfp_abc");
        assertThat(leida.negocioNombre).isEqualTo("Pepe Burger");
        assertThat(leida.impresorasRed).containsExactly("192.168.1.50:9100");
    }

    @Test
    void unFicheroRotoNoImpideArrancar() throws Exception {
        Files.writeString(carpeta.resolve("config.json"), "{ esto no es json");

        Configuracion config = new AlmacenConfiguracion(carpeta).cargar();

        assertThat(config.estaVinculado()).isFalse();
        assertThat(carpeta.resolve("config.json.roto")).exists();
    }

    @Test
    void ignoraCamposDesconocidos() throws Exception {
        Files.writeString(carpeta.resolve("config.json"), "{\"token\":\"dfp_x\",\"campoDeOtraVersion\":1}");

        assertThat(new AlmacenConfiguracion(carpeta).cargar().token).isEqualTo("dfp_x");
    }
}
