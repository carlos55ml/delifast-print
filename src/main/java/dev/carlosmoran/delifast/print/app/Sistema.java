package dev.carlosmoran.delifast.print.app;

import java.net.InetAddress;
import java.util.Locale;

import dev.carlosmoran.delifast.print.api.Modelos.SistemaOperativo;

/** Datos del ordenador que se envían al vincularlo. */
public final class Sistema {

    private Sistema() {
    }

    public static SistemaOperativo sistemaOperativo() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")
                ? SistemaOperativo.WINDOWS : SistemaOperativo.LINUX;
    }

    /** Nombre del equipo (máx. 60 caracteres); la web lo propone como nombre del ordenador. */
    public static String nombreEquipo() {
        String nombre = System.getenv("COMPUTERNAME");
        if (nombre == null || nombre.isBlank()) {
            nombre = System.getenv("HOSTNAME");
        }
        if (nombre == null || nombre.isBlank()) {
            try {
                nombre = InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                nombre = "Ordenador";
            }
        }
        nombre = nombre.strip();
        return nombre.length() > 60 ? nombre.substring(0, 60) : nombre;
    }
}
