package dev.carlosmoran.delifast.print.impresoras;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;

/**
 * Junta las impresoras que ve este ordenador: las instaladas en el sistema, las térmicas de red
 * (encontradas por {@link EscanerRed} o añadidas a mano) y, si está activada, la impresora de archivo.
 */
public class DetectorImpresoras {

    private final Supplier<List<String>> impresorasRed;
    private final Supplier<Boolean> conArchivo;
    private final Path carpetaArchivo;

    public DetectorImpresoras(Supplier<List<String>> impresorasRed, Supplier<Boolean> conArchivo, Path carpetaArchivo) {
        this.impresorasRed = impresorasRed;
        this.conArchivo = conArchivo;
        this.carpetaArchivo = carpetaArchivo;
    }

    public List<Impresora> detectar() {
        Map<String, Impresora> porClave = new LinkedHashMap<>();
        PrintService predeterminada = PrintServiceLookup.lookupDefaultPrintService();
        for (PrintService servicio : PrintServiceLookup.lookupPrintServices(null, null)) {
            if (esVirtualDeOficina(servicio.getName())) {
                continue;
            }
            boolean esPredeterminada = predeterminada != null && predeterminada.getName().equals(servicio.getName());
            Impresora impresora = new ImpresoraSistema(servicio, esPredeterminada);
            porClave.put(impresora.clave(), impresora);
        }
        for (String direccion : impresorasRed.get()) {
            try {
                Impresora impresora = ImpresoraRed.desde(direccion);
                porClave.putIfAbsent(impresora.clave(), impresora);
            } catch (RuntimeException e) {
                // dirección mal escrita en la configuración: se ignora
            }
        }
        if (Boolean.TRUE.equals(conArchivo.get())) {
            Impresora archivo = new ImpresoraArchivo(carpetaArchivo);
            porClave.put(archivo.clave(), archivo);
        }
        return new ArrayList<>(porClave.values());
    }

    /** Impresoras "de mentira" de Windows que no tienen sentido para tickets. */
    static boolean esVirtualDeOficina(String nombre) {
        String n = nombre.toLowerCase();
        return n.contains("microsoft print to pdf") || n.contains("microsoft xps") || n.equals("fax")
                || n.contains("onenote") || n.contains("send to onenote");
    }
}
