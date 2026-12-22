package dev.carlosmoran.delifast.print.impresoras;

import javax.print.Doc;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintException;
import javax.print.PrintService;
import javax.print.SimpleDoc;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.standard.JobName;

import dev.carlosmoran.delifast.print.api.Modelos.Conexion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;

/**
 * Impresora instalada en el sistema (USB o red con su driver). Se le mandan los bytes en bruto
 * ({@code RAW}), así el driver no los toca y la térmica recibe los comandos ESC/POS.
 */
public class ImpresoraSistema implements Impresora {

    private final PrintService servicio;
    private final boolean predeterminada;

    public ImpresoraSistema(PrintService servicio, boolean predeterminada) {
        this.servicio = servicio;
        this.predeterminada = predeterminada;
    }

    @Override
    public String clave() {
        return "SISTEMA:" + servicio.getName();
    }

    @Override
    public String nombre() {
        return servicio.getName();
    }

    @Override
    public String descripcion() {
        return predeterminada ? "Instalada · predeterminada del sistema" : "Instalada en el sistema";
    }

    @Override
    public void imprimir(byte[] datos, String nombreTrabajo) throws ErrorImpresion {
        DocFlavor sabor = DocFlavor.BYTE_ARRAY.AUTOSENSE;
        if (!servicio.isDocFlavorSupported(sabor)) {
            throw new ErrorImpresion("La impresora no acepta datos en bruto (revisa el driver)");
        }
        DocPrintJob trabajo = servicio.createPrintJob();
        Doc documento = new SimpleDoc(datos, sabor, null);
        HashPrintRequestAttributeSet atributos = new HashPrintRequestAttributeSet();
        atributos.add(new JobName(nombreTrabajo, null));
        try {
            trabajo.print(documento, atributos);
        } catch (PrintException e) {
            throw new ErrorImpresion("No se pudo imprimir: " + e.getMessage(), e);
        }
    }

    @Override
    public ImpresoraDetectada comoDetectada() {
        return new ImpresoraDetectada(clave(), Conexion.SISTEMA, servicio.getName(), null, null);
    }
}
