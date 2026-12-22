package dev.carlosmoran.delifast.print.impresoras;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import dev.carlosmoran.delifast.print.api.Modelos.Conexion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;

/**
 * Impresora virtual para desarrollo y demostraciones: guarda cada trabajo como {@code .bin} (ESC/POS) y,
 * si se le pasa, su vista previa en {@code .txt}.
 */
public class ImpresoraArchivo implements Impresora {

    private static final DateTimeFormatter MARCA = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final Path carpeta;

    public ImpresoraArchivo(Path carpeta) {
        this.carpeta = carpeta;
    }

    public Path carpeta() {
        return carpeta;
    }

    /** Nombre con el que se informa al backend. Va como SISTEMA porque el contrato solo tiene SISTEMA y RED. */
    public static final String NOMBRE_SISTEMA = "DeliFast impresora virtual";

    @Override
    public String clave() {
        return "SISTEMA:" + NOMBRE_SISTEMA;
    }

    @Override
    public String nombre() {
        return "Impresora virtual (archivo)";
    }

    @Override
    public String descripcion() {
        return "Virtual · guarda en una carpeta";
    }

    @Override
    public void imprimir(byte[] datos, String nombreTrabajo) throws ErrorImpresion {
        guardar(datos, null, nombreTrabajo);
    }

    /** Guarda los bytes y la vista previa en texto. */
    public void guardar(byte[] datos, String vistaPrevia, String nombreTrabajo) throws ErrorImpresion {
        String base = MARCA.format(LocalDateTime.now()) + "-" + nombreTrabajo.replaceAll("[^A-Za-z0-9_-]+", "_");
        try {
            Files.createDirectories(carpeta);
            Files.write(carpeta.resolve(base + ".bin"), datos);
            if (vistaPrevia != null) {
                Files.writeString(carpeta.resolve(base + ".txt"), vistaPrevia);
            }
        } catch (IOException e) {
            throw new ErrorImpresion("No se pudo guardar el ticket en " + carpeta, e);
        }
    }

    @Override
    public ImpresoraDetectada comoDetectada() {
        return new ImpresoraDetectada(clave(), Conexion.SISTEMA, NOMBRE_SISTEMA, null, null);
    }
}
