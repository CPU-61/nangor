package nangorblast.ui.gui;

import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import nangorblast.core.Direction;

/**
 * Mengelola pemuatan (preloading) dan caching seluruh aset visual (gambar PNG & font TTF).
 *
 * Tujuan Desain:
 * - Mencegah lag/stuttering: ImageIO.read() mahal jika dipanggil berulang kali di dalam
 *   paintComponent() (20 FPS), sehingga semua gambar dimuat sekali di awal ke dalam HashMap.
 * - Single Responsibility Principle (SRP): Memisahkan urusan I/O file aset dari logika
 *   penggambaran layar di GamePanel dan GuiMain.
 */
public class AssetManager {
    private final Path root;                                         // Direktori akar folder aset (mis. "assets/")
    private final Map<String, BufferedImage> cache = new HashMap<>(); // Cache gambar (key = path relatif)
    private final Font baseTitleFont;                                // Font dasar untuk judul/HUD (PressStart2P)
    private final Font baseBodyFont;                                 // Font dasar untuk teks detail (VT323)

    /** Memuat seluruh gambar dan font saat aplikasi pertama kali dijalankan. */
    public AssetManager(Path assetRoot) {
        this.root = assetRoot;
        preloadAll();
        this.baseTitleFont = loadBaseFont("fonts/PressStart2P-Regular.ttf");
        this.baseBodyFont = loadBaseFont("fonts/VT323-Regular.ttf");
    }

    /**
     * Memuat file TrueType Font (.ttf) dari folder aset.
     * Jika file font gagal dimuat/tidak ada, gunakan font bawaan "Monospaced" agar aplikasi tidak crash.
     */
    private Font loadBaseFont(String relPath) {
        try {
            File fontFile = root.resolve(relPath).toFile();
            return Font.createFont(Font.TRUETYPE_FONT, fontFile);
        } catch (Exception e) {
            return new Font("Monospaced", Font.BOLD, 12);
        }
    }

    /** Menghasilkan turunan font judul dengan ukuran `size` tertentu (Font bersifat immutable). */
    public Font titleFont(float size) {
        return baseTitleFont.deriveFont(Font.PLAIN, size);
    }

    /** Menghasilkan turunan font isi/detail dengan ukuran `size` tertentu. */
    public Font bodyFont(float size) {
        return baseBodyFont.deriveFont(Font.PLAIN, size);
    }

    /**
     * Membaca seluruh file sprite PNG ke dalam `cache` di awal.
     * Menggunakan pendekatan fail-fast: langsung melempar IllegalStateException jika ada aset
     * yang hilang atau rusak agar bug langsung terdeteksi saat startup.
     */
    private void preloadAll() {
        String[] files = {
            // Aset tile peta, bom, ledakan, dan menu utama
            "block_destructible.png", "block_indestructible.png",
            "bomb_normal.png", "bomb_pumped.png", "bomb_remote.png",
            "exit.png", "explosion.png", "floor.png",
            "gate_closed.png", "gate_open.png", "logo.png",
            "title_screen.png",

            // Aset Power-Up, mekanisme arena, dan efek serangan boss
            "powerUp_bomb.png", "powerUp_fire.png", "powerUp_heart.png",
            "powerUp_remote.png", "powerUp_speed.png",
            "switch.png", "warning.png", "water_tile.png", "wave.png",

            // Aset sprite Boss Leviathan dan Normal Enemy (4 arah hadap)
            "bos/leviathan.png",
            "enemy/enemy_down.png", "enemy/enemy_left.png",
            "enemy/enemy_right.png", "enemy/enemy_up.png",

            // Aset sprite animasi Player (4 arah x 3 frame: diam, langkah kiri, langkah kanan)
            "player/player_down.png", "player/player_down_left.png",
            "player/player_down_right.png",
            "player/player_left.png", "player/player_left_left.png",
            "player/player_left_right.png",
            "player/player_right.png", "player/player_right_left.png",
            "player/player_right_right.png",
            "player/player_up.png", "player/player_up_left.png",
            "player/player_up_right.png"
        };

        for (String relPath : files) {
            try {
                BufferedImage img = ImageIO.read(
                    root.resolve(relPath).toFile()
                );

                if (img == null) {
                    throw new IOException(
                        "Format gambar tidak dikenali: " + relPath
                    );
                }

                cache.put(relPath, img);

            } catch (IOException e) {
                throw new IllegalStateException(
                    "Gagal memuat asset: " + root.resolve(relPath), e
                );
            }
        }
    }

    /** Mengambil gambar dari cache berdasarkan key path relatifnya (kompleksitas waktu O(1)). */
    public BufferedImage get(String key) {
        return cache.get(key);
    }

    /**
     * Memilih sprite Player sesuai arah hadap (`dir`) dan frame langkah kaki (`stepFrame`):
     * 1 = kaki kiri, 2 = kaki kanan, selain itu (0) = berdiri diam.
     */
    public BufferedImage getPlayerSprite(Direction dir, int stepFrame) {
        String d = dir.name().toLowerCase();

        return switch (stepFrame) {
            case 1 -> get("player/player_" + d + "_left.png");
            case 2 -> get("player/player_" + d + "_right.png");
            default -> get("player/player_" + d + ".png");
        };
    }

    /** Mengambil sprite Normal Enemy sesuai arah geraknya (UP, DOWN, LEFT, RIGHT). */
    public BufferedImage getEnemySprite(Direction dir) {
        return get("enemy/enemy_" + dir.name().toLowerCase() + ".png");
    }
}