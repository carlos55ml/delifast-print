package dev.carlosmoran.delifast.print.impresoras;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Busca térmicas de red en la subred del ordenador (/24) probando el puerto 9100. Tarda unos segundos
 * y solo se lanza al arrancar o al pulsar "Buscar impresoras de red".
 */
public class EscanerRed {

    private static final int TIEMPO_CONEXION_MS = 300;

    public List<String> buscar() {
        Set<String> encontradas = new TreeSet<>();
        try (ExecutorService hilos = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> pruebas = new ArrayList<>();
            for (String prefijo : prefijosLocales()) {
                for (int i = 1; i < 255; i++) {
                    String host = prefijo + i;
                    pruebas.add(hilos.submit(() -> abierto(host, ImpresoraRed.PUERTO_POR_DEFECTO) ? host : null));
                }
            }
            for (Future<String> prueba : pruebas) {
                try {
                    String host = prueba.get();
                    if (host != null) {
                        encontradas.add(host + ":" + ImpresoraRed.PUERTO_POR_DEFECTO);
                    }
                } catch (Exception e) {
                    // esa dirección no responde
                }
            }
        }
        return new ArrayList<>(encontradas);
    }

    private static boolean abierto(String host, int puerto) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, puerto), TIEMPO_CONEXION_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** "192.168.1." para cada interfaz IPv4 privada activa (no bucle local ni VPN de /32). */
    static List<String> prefijosLocales() {
        Set<String> prefijos = new TreeSet<>();
        try {
            for (NetworkInterface interfaz : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!interfaz.isUp() || interfaz.isLoopback() || interfaz.isVirtual()) {
                    continue;
                }
                for (InterfaceAddress direccion : interfaz.getInterfaceAddresses()) {
                    InetAddress ip = direccion.getAddress();
                    if (ip instanceof Inet4Address && ip.isSiteLocalAddress() && direccion.getNetworkPrefixLength() >= 16
                            && direccion.getNetworkPrefixLength() <= 24) {
                        String texto = ip.getHostAddress();
                        prefijos.add(texto.substring(0, texto.lastIndexOf('.') + 1));
                    }
                }
            }
        } catch (SocketException e) {
            return List.of();
        }
        return new ArrayList<>(prefijos);
    }
}
