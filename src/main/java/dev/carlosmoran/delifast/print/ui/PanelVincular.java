package dev.carlosmoran.delifast.print.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.time.Duration;
import java.time.OffsetDateTime;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;

import dev.carlosmoran.delifast.print.app.Agente;

/** P01: código de vinculación y botón "Vincular en la web". */
final class PanelVincular extends JPanel {

    /** Campo de solo lectura (no una etiqueta) para poder seleccionar y copiar el código. */
    private final JTextField codigo = new JTextField("····-····");
    private final JButton copiar = new JButton("Copiar código");
    private final JLabel caducidad;
    private final JButton vincularEnWeb = Componentes.botonDegradado("Vincular en la web");
    private final Componentes.Pastilla estado = new Componentes.Pastilla();
    private final JButton otroCodigo;

    private String url;
    private OffsetDateTime expiraEn;

    PanelVincular(Agente agente) {
        super(new BorderLayout());
        setBackground(Tema.BLANCO);
        setBorder(BorderFactory.createEmptyBorder(28, Componentes.MARGEN, 28, Componentes.MARGEN));

        JPanel c = Componentes.columna();
        c.add(new Logo(30.77f));
        c.add(Componentes.hueco(28));
        c.add(Componentes.etiqueta("Vincula este ordenador", Tema.titulo(22f), Tema.TEXTO));
        c.add(Componentes.hueco(12));
        c.add(Componentes.parrafo("En el panel de DeliFast, entra en Configuración › Impresoras › Vincular ordenador "
                + "y escribe este código:", Tema.texto(Font.PLAIN, 15f), Tema.TEXTO_SECUNDARIO));
        c.add(Componentes.hueco(16));

        codigo.setFont(Tema.titulo(30f));
        codigo.setForeground(Tema.ROJO);
        codigo.setHorizontalAlignment(SwingConstants.CENTER);
        codigo.setEditable(false);
        codigo.setOpaque(false);
        codigo.setBorder(BorderFactory.createEmptyBorder());
        codigo.setSelectionColor(new Color(0xF7C4C4));
        codigo.setSelectedTextColor(Tema.ROJO);
        codigo.putClientProperty("JComponent.outline", null);
        codigo.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.TEXT_CURSOR));
        codigo.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                codigo.selectAll(); // un clic selecciona el código entero
            }
        });
        JPanel caja = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                Iconos.suavizar(g2);
                g2.setColor(Tema.ROJO_CLARO);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 16, 16));
                g2.dispose();
            }
        };
        caja.setOpaque(false);
        caja.add(codigo);
        caja.setPreferredSize(new Dimension(400, 76));
        c.add(Componentes.anchoCompleto(caja));
        c.add(Componentes.hueco(14));

        caducidad = Componentes.etiqueta(" ", Tema.texto(Font.PLAIN, 13f), Tema.TEXTO_SECUNDARIO);
        JPanel filaCaducidad = new JPanel(new BorderLayout());
        filaCaducidad.setOpaque(false);
        filaCaducidad.add(caducidad, BorderLayout.WEST);
        filaCaducidad.add(copiar, BorderLayout.EAST);
        c.add(Componentes.anchoCompleto(filaCaducidad));
        c.add(Componentes.hueco(16));

        vincularEnWeb.addActionListener(e -> Escritorio.abrir(url));
        c.add(vincularEnWeb);
        c.add(Componentes.hueco(16));
        c.add(Componentes.parrafo("Abre el panel con el código ya puesto: solo tienes que pulsar Vincular. "
                + "También puedes escribirlo a mano desde otro dispositivo.", Tema.texto(Font.PLAIN, 13f),
                Tema.TEXTO_SECUNDARIO));
        c.add(Componentes.hueco(16));

        JPanel abajo = new JPanel(new BorderLayout());
        abajo.setOpaque(false);
        abajo.setAlignmentX(0f);
        abajo.add(estado, BorderLayout.WEST);
        copiar.setFont(Tema.texto(Font.PLAIN, 13f));
        copiar.setForeground(Tema.ROJO);
        copiar.setBorderPainted(false);
        copiar.setBorder(BorderFactory.createEmptyBorder());
        copiar.setContentAreaFilled(false);
        copiar.setFocusPainted(false);
        copiar.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        copiar.addActionListener(e -> {
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(codigo.getText()), null);
            copiar.setText("¡Copiado!");
            Timer vuelta = new Timer(2000, ev -> copiar.setText("Copiar código"));
            vuelta.setRepeats(false);
            vuelta.start();
        });
        otroCodigo = new JButton("Pedir otro código");
        otroCodigo.setFont(Tema.texto(Font.PLAIN, 13f));
        otroCodigo.setForeground(Tema.ROJO);
        otroCodigo.setBorderPainted(false);
        otroCodigo.setContentAreaFilled(false);
        otroCodigo.setFocusPainted(false);
        otroCodigo.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        otroCodigo.addActionListener(e -> agente.pedirOtroCodigo());
        abajo.add(otroCodigo, BorderLayout.EAST);
        c.add(Componentes.anchoCompleto(abajo));

        add(c, BorderLayout.NORTH);

        new Timer(15_000, e -> pintarCaducidad()).start();
    }

    void mostrar(Agente.Instantanea instantanea) {
        boolean hayCodigo = instantanea.codigo() != null;
        codigo.setText(hayCodigo ? instantanea.codigo() : "····-····");
        codigo.setForeground(hayCodigo ? Tema.ROJO : new Color(0xE8A6A6));
        url = instantanea.urlVinculacion();
        expiraEn = instantanea.codigoExpiraEn();
        vincularEnWeb.setEnabled(url != null);
        otroCodigo.setVisible(hayCodigo);
        copiar.setVisible(hayCodigo);
        codigo.setFocusable(hayCodigo);
        pintarCaducidad();

        String mensaje = instantanea.mensaje() == null ? "Pidiendo un código…" : instantanea.mensaje();
        boolean normal = mensaje.startsWith("Esperando") || mensaje.startsWith("Pidiendo");
        Color texto = normal ? Tema.AVISO_TEXTO : Tema.ERROR;
        estado.mostrar(Iconos.impresora(16, texto, null), mensaje, texto, normal ? Tema.AVISO_FONDO : Tema.ERROR_FONDO);
    }

    private void pintarCaducidad() {
        if (expiraEn == null) {
            caducidad.setText(" ");
            return;
        }
        long minutos = (long) Math.ceil(Duration.between(OffsetDateTime.now(), expiraEn).toSeconds() / 60.0);
        if (minutos <= 0) {
            caducidad.setText("El código ha caducado. Pidiendo otro…");
        } else {
            caducidad.setText("El código caduca en " + minutos + (minutos == 1 ? " minuto." : " minutos."));
        }
    }
}
