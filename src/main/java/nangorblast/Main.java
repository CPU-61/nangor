package nangorblast;

import nangorblast.ui.gui.GuiMain;

import java.util.Arrays;

/**
 * Titik masuk (entry point) utama program Nangor Blast.
 * Bertugas menerima argumen CLI opsional dan meluncurkan antarmuka Swing (GuiMain).
 */
public class Main {
    public static void main(String[] args) {
        String[] guiArgs = args;

        // Kompatibilitas mundur: jika program dijalankan dengan flag "--gui" di argumen pertama
        // (mis. dari skrip/README versi awal), buang argumen indeks ke-0 agar sisa argumen
        // [path map] dan [path folder assets] bergeser ke indeks 0 dan 1.
        if (args.length > 0 && args[0].equalsIgnoreCase("--gui")) {
            guiArgs = Arrays.copyOfRange(args, 1, args.length);
        }

        // Teruskan argumen yang sudah bersih ke GuiMain untuk memulai aplikasi GUI
        GuiMain.main(guiArgs);
    }
}