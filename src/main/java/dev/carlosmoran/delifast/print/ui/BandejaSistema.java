package dev.carlosmoran.delifast.print.ui;

import java.awt.AWTException;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.util.Map;
import java.util.Optional;

import javax.swing.SwingUtilities;

import dev.carlosmoran.delifast.print.app.Agente;
import dev.carlosmoran.delifast.print.app.Version;

/** Icono en la bandeja: verde conectado, amarillo reconectando/vinculando, rojo error. */
public final class BandejaSistema {

    private final TrayIcon icono;
    private final Map<Agente.Estado, Image> imagenes;
    private Agente.Estado anterior;

    private BandejaSistema(TrayIcon icono, Map<Agente.Estado, Image> imagenes) {
        this.icono = icono;
        this.imagenes = imagenes;
    }

    /** Vacío si el escritorio no tiene bandeja (algunos Linux sin extensión de iconos). */
    public static Optional<BandejaSistema> instalar(Agente agente, Runnable abrirVentana, Runnable abrirPanel,
                                                    Runnable salir) {
        if (!SystemTray.isSupported()) {
            return Optional.empty();
        }
        SystemTray bandeja = SystemTray.getSystemTray();
        int lado = Math.max(16, bandeja.getTrayIconSize().height);
        Map<Agente.Estado, Image> imagenes = Map.of(
                Agente.Estado.CONECTADO, Iconos.imagen(lado, Tema.EXITO),
                Agente.Estado.RECONECTANDO, Iconos.imagen(lado, Tema.AVISO),
                Agente.Estado.VINCULANDO, Iconos.imagen(lado, Tema.AVISO),
                Agente.Estado.ERROR, Iconos.imagen(lado, Tema.ERROR));

        PopupMenu menu = new PopupMenu();
        MenuItem version = new MenuItem("DeliFast Print " + Version.ACTUAL);
        version.setEnabled(false);
        menu.add(version);
        menu.addSeparator();
        MenuItem abrir = new MenuItem("Abrir DeliFast Print");
        abrir.addActionListener(e -> SwingUtilities.invokeLater(abrirVentana));
        MenuItem panel = new MenuItem("Abrir el panel de DeliFast");
        panel.addActionListener(e -> abrirPanel.run());
        MenuItem buscar = new MenuItem("Buscar impresoras de red");
        buscar.addActionListener(e -> agente.buscarImpresorasRed());
        MenuItem cerrar = new MenuItem("Salir");
        cerrar.addActionListener(e -> salir.run());
        menu.add(abrir);
        menu.add(panel);
        menu.add(buscar);
        menu.addSeparator();
        menu.add(cerrar);

        TrayIcon icono = new TrayIcon(imagenes.get(Agente.Estado.RECONECTANDO), "DeliFast Print", menu);
        icono.setImageAutoSize(true);
        icono.addActionListener(e -> SwingUtilities.invokeLater(abrirVentana));
        try {
            bandeja.add(icono);
        } catch (AWTException e) {
            return Optional.empty();
        }
        BandejaSistema resultado = new BandejaSistema(icono, imagenes);
        agente.alCambiar(i -> SwingUtilities.invokeLater(() -> resultado.mostrar(i)));
        return Optional.of(resultado);
    }

    private void mostrar(Agente.Instantanea i) {
        icono.setImage(imagenes.get(i.estado()));
        String texto = switch (i.estado()) {
            case CONECTADO -> "DeliFast Print · Conectado" + (i.negocio() == null ? "" : " · " + i.negocio());
            case RECONECTANDO -> "DeliFast Print · Reconectando…";
            case VINCULANDO -> "DeliFast Print · Sin vincular" + (i.codigo() == null ? "" : " · código " + i.codigo());
            case ERROR -> "DeliFast Print · Error: " + (i.mensaje() == null ? "" : i.mensaje());
        };
        icono.setToolTip(texto.length() > 120 ? texto.substring(0, 120) : texto);
        if (i.estado() == Agente.Estado.ERROR && anterior != Agente.Estado.ERROR) {
            icono.displayMessage("No se pudo imprimir un ticket", i.mensaje(), TrayIcon.MessageType.ERROR);
        } else if (i.estado() == Agente.Estado.CONECTADO && anterior == Agente.Estado.VINCULANDO) {
            icono.displayMessage("Ordenador vinculado", "DeliFast Print ya imprime los tickets de "
                    + (i.negocio() == null ? "tu negocio" : i.negocio()) + ".", TrayIcon.MessageType.INFO);
        }
        anterior = i.estado();
    }

    public void avisar(String titulo, String texto) {
        icono.displayMessage(titulo, texto, TrayIcon.MessageType.INFO);
    }

    /** Añade una opción al principio del menú (p. ej. "Instalar la versión 1.1.0"). */
    public void anadirOpcion(String texto, Runnable accion) {
        MenuItem opcion = new MenuItem(texto);
        opcion.addActionListener(e -> accion.run());
        icono.getPopupMenu().insert(opcion, 2); // tras la versión y su separador
    }

    public void quitar() {
        SystemTray.getSystemTray().remove(icono);
    }
}
