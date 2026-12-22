package dev.carlosmoran.delifast.print.impresoras;

import java.io.IOException;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;

import dev.carlosmoran.delifast.print.api.Modelos.Conexion;
import dev.carlosmoran.delifast.print.api.Modelos.ImpresoraDetectada;

/** Térmica de red sin driver: se le mandan los bytes por TCP al puerto 9100 (RAW/JetDirect). */
public class ImpresoraRed implements Impresora {

    public static final int PUERTO_POR_DEFECTO = 9100;

    private final String host;
    private final int puerto;

    public ImpresoraRed(String host, int puerto) {
        this.host = host;
        this.puerto = puerto;
    }

    /** Lee {@code host} o {@code host:puerto}. */
    public static ImpresoraRed desde(String direccion) {
        String limpia = direccion.strip();
        int dosPuntos = limpia.lastIndexOf(':');
        if (dosPuntos > 0 && limpia.indexOf(':') == dosPuntos) {
            return new ImpresoraRed(limpia.substring(0, dosPuntos), Integer.parseInt(limpia.substring(dosPuntos + 1)));
        }
        return new ImpresoraRed(limpia, PUERTO_POR_DEFECTO);
    }

    public String direccion() {
        return host + ":" + puerto;
    }

    @Override
    public String clave() {
        return "RED:" + direccion();
    }

    @Override
    public String nombre() {
        return "Impresora de red " + host;
    }

    @Override
    public String descripcion() {
        return puerto == PUERTO_POR_DEFECTO ? "Red · " + host : "Red · " + direccion();
    }

    @Override
    public void imprimir(byte[] datos, String nombreTrabajo) throws ErrorImpresion {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, puerto), 4000);
            socket.setSoTimeout(10_000);
            OutputStream salida = socket.getOutputStream();
            salida.write(datos);
            salida.flush();
        } catch (ConnectException | SocketTimeoutException e) {
            throw new ErrorImpresion("Impresora sin conexión", e);
        } catch (IOException e) {
            throw new ErrorImpresion("Error de red con la impresora: " + e.getMessage(), e);
        }
    }

    @Override
    public ImpresoraDetectada comoDetectada() {
        return new ImpresoraDetectada(clave(), Conexion.RED, null, host, puerto);
    }
}
