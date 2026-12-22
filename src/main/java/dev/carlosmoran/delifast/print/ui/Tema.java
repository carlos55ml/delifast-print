package dev.carlosmoran.delifast.print.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;

import javax.swing.UIManager;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;

/** Colores y tipografías del sistema de diseño de Figma (los mismos tokens que la web). */
public final class Tema {

    public static final Color ROJO = new Color(0xD63031);
    public static final Color NARANJA = new Color(0xF57C00);
    public static final Color ROJO_CLARO = new Color(0xFDECEA);

    public static final Color TEXTO = new Color(0x1E1E1E);
    public static final Color TEXTO_SECUNDARIO = new Color(0x6B6B6B);
    public static final Color BORDE = new Color(0xE6E6E6);
    public static final Color FONDO_TARJETA = new Color(0xF7F7F7);
    public static final Color BLANCO = Color.WHITE;

    public static final Color EXITO = new Color(0x2E9E5B);
    public static final Color EXITO_TEXTO = new Color(0x237A46);
    public static final Color EXITO_FONDO = new Color(0xE5F5EB);
    public static final Color AVISO = new Color(0xF2A900);
    public static final Color AVISO_TEXTO = new Color(0x8A6100);
    public static final Color AVISO_FONDO = new Color(0xFFF5D9);
    public static final Color ERROR = new Color(0xC62828);
    public static final Color ERROR_FONDO = new Color(0xFDECEA);

    private static Font poppinsBold;
    private static Font poppinsBoldItalic;
    private static Font poppinsSemiBold;

    private Tema() {
    }

    /** FlatLaf claro con Inter y los colores de la marca. Llamar antes de crear ningún componente. */
    public static void aplicar() {
        FlatInterFont.install();
        FlatLaf.setPreferredFontFamily(FlatInterFont.FAMILY);
        FlatLightLaf.setup();
        UIManager.put("defaultFont", UIManager.getFont("defaultFont").deriveFont(14f));
        UIManager.put("Component.focusColor", NARANJA);
        UIManager.put("Component.accentColor", ROJO);
        UIManager.put("Panel.background", BLANCO);
        UIManager.put("ScrollBar.width", 8);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollPane.border", javax.swing.BorderFactory.createEmptyBorder());
    }

    public static Font titulo(float tamano) {
        cargarPoppins();
        return poppinsBold.deriveFont(tamano);
    }

    public static Font subtitulo(float tamano) {
        cargarPoppins();
        return poppinsSemiBold.deriveFont(tamano);
    }

    public static Font logo(float tamano, boolean cursiva) {
        cargarPoppins();
        return (cursiva ? poppinsBoldItalic : poppinsBold).deriveFont(tamano);
    }

    /** Inter (la tipografía por defecto) con el estilo y tamaño pedidos. */
    public static Font texto(int estilo, float tamano) {
        Font base = UIManager.getFont("defaultFont");
        if (base == null) {
            base = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
        }
        return base.deriveFont(estilo, tamano);
    }

    private static synchronized void cargarPoppins() {
        if (poppinsBold != null) {
            return;
        }
        poppinsBold = cargar("Poppins-Bold.ttf", Font.BOLD);
        poppinsBoldItalic = cargar("Poppins-BoldItalic.ttf", Font.BOLD | Font.ITALIC);
        poppinsSemiBold = cargar("Poppins-SemiBold.ttf", Font.BOLD);
    }

    private static Font cargar(String fichero, int estiloRespaldo) {
        try (InputStream entrada = Tema.class.getResourceAsStream("/dev/carlosmoran/delifast/print/fuentes/" + fichero)) {
            if (entrada == null) {
                throw new IOException("No está " + fichero);
            }
            Font fuente = Font.createFont(Font.TRUETYPE_FONT, entrada);
            GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(fuente);
            return fuente;
        } catch (IOException | FontFormatException e) {
            return new Font(Font.SANS_SERIF, estiloRespaldo, 14);
        }
    }
}
