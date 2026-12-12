package nangorblast.ui.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import nangorblast.core.GameLoop;
import nangorblast.core.GameWorld;

/**
 * Controller utama antarmuka grafis (Swing) yang mengatur perpindahan layar
 * dan siklus hidup thread permainan.
 */
public class GuiMain {
    // Path default konfigurasi peta Blue Resort
    private static final String DEFAULT_MAP = "config/blue_resort.txt";

    // Palet warna tema gelap (Slate) untuk layar Controls & kartu UI
    private static final Color BG_DARK = new Color(15, 23, 42);
    private static final Color CARD_BG = new Color(30, 41, 59);
    private static final Color BORDER_ACCENT = new Color(56, 189, 248);

    private final JFrame frame;          // Jendela utama aplikasi desktop
    private final AssetManager assets;   // Cache seluruh sprite gambar dan font pixel
    private final Path mapPath;          // Path file peta yang akan dimuat saat Start Game
    private GameLoop activeLoop;         // Referensi loop yang sedang berjalan (null saat di menu)

    public GuiMain(Path mapPath, Path assetPath) {
        this.mapPath = mapPath;
        this.assets = new AssetManager(assetPath); // Preload semua gambar & font saat aplikasi dibuka

        // Konfigurasi dasar window utama
        this.frame = new JFrame("Nangor Blast");
        this.frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.frame.setResizable(false); // Kunci ukuran window agar rasio tile grid tetap presisi

        // Listener saat tombol close [X] window ditekan: hentikan thread GameLoop dengan bersih
        this.frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (activeLoop != null) {
                    activeLoop.stop();
                }
            }
        });

        showMenu();                   // Tampilkan layar menu utama pertama kali
        this.frame.setVisible(true);  // Munculkan window ke layar
    }

    // =========================
    // MAIN MENU / COVER
    // =========================

    /** Menampilkan layar cover utama dengan gambar latar dan 3 tombol aksi di tengah. */
    private void showMenu() {
        // Gunakan custom panel (BackgroundPanel) yang menggambar title_screen.png penuh
        BackgroundPanel menu =
                new BackgroundPanel(assets.get("title_screen.png"));

        // Kontainer tombol vertikal (BoxLayout Y_AXIS) dengan latar transparan
        JPanel actions = new JPanel();
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        actions.setOpaque(false);

        // Buat 3 tombol utama beserta event handler-nya (lambda ActionListener)
        JButton btnStart = createButton(
                "START GAME", e -> startGame());

        JButton btnHelp = createButton(
                "HOW TO PLAY", e -> showControls());

        JButton btnExit = createButton(
                "EXIT", e -> System.exit(0));

        // Susun tombol dari atas ke bawah dengan jarak vertikal 8 piksel
        actions.add(btnStart);
        actions.add(Box.createVerticalStrut(8));
        actions.add(btnHelp);
        actions.add(Box.createVerticalStrut(8));
        actions.add(btnExit);

        actions.setPreferredSize(new Dimension(180, 124));

        // Tempelkan panel tombol di posisi vertikal 62% dari tinggi layar (tepat di tengah karakter)
        menu.setOverlay(actions, 0.62f);

        // Pasang panel menu ke JFrame, sesuaikan ukuran window (pack), lalu tengahkan di monitor
        frame.setContentPane(menu);
        frame.pack();
        frame.setLocationRelativeTo(null);
    }

    // =========================
    // BUTTON STYLE
    // =========================

    /** Factory helper untuk membuat tombol menu utama bergaya retro kuning-cokelat. */
    private JButton createButton(
            String text,
            ActionListener action) {

        JButton btn = new JButton(text);

        // Kunci ukuran minimum, maksimum, dan preferred agar BoxLayout tidak mengubah dimensi tombol
        Dimension size = new Dimension(180, 36);
        btn.setPreferredSize(size);
        btn.setMinimumSize(size);
        btn.setMaximumSize(size);

        btn.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Terapkan font pixel (PressStart2P) dan warna tema emas
        btn.setFont(assets.titleFont(8f));
        btn.setBackground(new Color(255, 195, 0));
        btn.setForeground(new Color(45, 25, 10));

        btn.setFocusPainted(false); // Hilangkan garis fokus bawaan Swing di sekitar teks
        btn.setOpaque(true);

        btn.setBorder(BorderFactory.createLineBorder(
                new Color(120, 65, 10), 2
        ));

        btn.setCursor(Cursor.getPredefinedCursor(
                Cursor.HAND_CURSOR
        ));

        btn.addActionListener(action);

        return btn;
    }

    // =========================
    // CONTROLS & CARA BERMAIN
    // =========================

    /** Menampilkan layar panduan tombol kontrol dan mekanisme permainan (2 kolom). */
    private void showControls() {
        // Panel akar memakai BorderLayout (atas: judul, tengah: 2 kartu panduan, bawah: tombol kembali)
        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BG_DARK);
        root.setBorder(BorderFactory.createEmptyBorder(
                24, 28, 24, 28
        ));

        JLabel header = new JLabel(
                "CONTROLS & CARA BERMAIN",
                SwingConstants.CENTER
        );

        header.setFont(assets.titleFont(16f));
        header.setForeground(BORDER_ACCENT);

        root.add(header, BorderLayout.NORTH);

        // Kontainer 1 baris 2 kolom sejajar (GridLayout) untuk kartu Kontrol dan kartu Objektif
        JPanel content = new JPanel(
                new GridLayout(1, 2, 16, 0)
        );

        content.setOpaque(false);
        content.add(buildKeyCard());
        content.add(buildMechanicCard());

        root.add(content, BorderLayout.CENTER);

        // Bagian bawah berisi tombol KEMBALI
        JPanel bottom = new JPanel(
                new FlowLayout(FlowLayout.CENTER, 0, 0)
        );

        bottom.setOpaque(false);

        JButton btnBack = createPixelButton(
                "KEMBALI", e -> showMenu());

        bottom.add(btnBack);
        root.add(bottom, BorderLayout.SOUTH);

        // Shortcut keyboard: menekan tombol ESC kapan saja di layar ini akan kembali ke menu utama
        root.registerKeyboardAction(
                e -> showMenu(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        frame.setContentPane(root);
        frame.pack();
        frame.setLocationRelativeTo(null);
    }

    /** Membangun kartu kiri yang berisi daftar binding tombol keyboard dan fungsinya. */
    private JPanel buildKeyCard() {
        JPanel card = createCardPanel("TOMBOL KONTROL");

        String[][] bindings = {
            {"WASD / PANAH", "Bergerak (lambat 50% di air)"},
            {"SPASI", "Pasang bom aktif"},
            {"E", "Detonasi semua Remote Bomb"},
            {"1 / 2 / 3", "Ganti Normal / Pumped / Remote"},
            {"P / C", "Jeda / Lanjut permainan"},
            {"R / Q", "Restart / Menu (Jeda & Over)"}
        };

        for (String[] row : bindings) {
            JPanel line = new JPanel(
                    new BorderLayout(10, 0)
            );

            line.setOpaque(false);
            line.setAlignmentX(Component.LEFT_ALIGNMENT);
            line.setMaximumSize(
                    new Dimension(Integer.MAX_VALUE, 32)
            );

            // Badge kotak tombol (kiri)
            JLabel keyBadge = new JLabel(
                    row[0], SwingConstants.CENTER
            );

            keyBadge.setFont(assets.titleFont(8f));
            keyBadge.setForeground(new Color(250, 204, 21));
            keyBadge.setOpaque(true);
            keyBadge.setBackground(BG_DARK);

            keyBadge.setBorder(
                    BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(
                                    new Color(71, 85, 105)
                            ),
                            BorderFactory.createEmptyBorder(
                                    5, 8, 5, 8
                            )
                    )
            );

            keyBadge.setPreferredSize(
                    new Dimension(118, 26)
            );

            // Teks keterangan aksi (kanan)
            JLabel desc = new JLabel(row[1]);
            desc.setFont(assets.bodyFont(18f));
            desc.setForeground(new Color(226, 232, 240));

            line.add(keyBadge, BorderLayout.WEST);
            line.add(desc, BorderLayout.CENTER);

            card.add(line);
            card.add(Box.createVerticalStrut(8));
        }

        return card;
    }

    /** Membangun kartu kanan yang menampilkan ikon sprite dan ringkasan jenis bom serta objektif. */
    private JPanel buildMechanicCard() {
        JPanel card = createCardPanel("BOM & OBJEKTIF");

        card.add(createSpriteRow(
                "bomb_normal.png",
                "[1] Normal Bomb: Ledakan standar."
        ));

        card.add(Box.createVerticalStrut(8));

        card.add(createSpriteRow(
                "bomb_pumped.png",
                "[2] Pumped Bomb: Jangkauan +1 tile."
        ));

        card.add(Box.createVerticalStrut(8));

        card.add(createSpriteRow(
                "bomb_remote.png",
                "[3] Remote Bomb: Ledakkan pakai [E]."
        ));

        card.add(Box.createVerticalStrut(8));

        card.add(createSpriteRow(
                "bos/leviathan.png",
                "Serang Boss saat berkedip kuning!"
        ));

        card.add(Box.createVerticalStrut(8));

        card.add(createSpriteRow(
                "exit.png",
                "Kalahkan semua musuh, lalu ke Exit."
        ));

        return card;
    }

    /** Helper pembuat wadah kartu gelap ber-border dengan judul section di bagian atas. */
    private JPanel createCardPanel(String sectionTitle) {
        JPanel card = new JPanel();

        card.setLayout(new BoxLayout(
                card, BoxLayout.Y_AXIS
        ));

        card.setBackground(CARD_BG);

        card.setBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(
                                new Color(51, 65, 85), 2
                        ),
                        BorderFactory.createEmptyBorder(
                                14, 16, 14, 16
                        )
                )
        );

        JLabel title = new JLabel(sectionTitle);

        title.setFont(assets.titleFont(10f));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        card.add(title);
        card.add(Box.createVerticalStrut(12));

        return card;
    }

    /** Helper pembuat 1 baris informasi yang terdiri dari ikon sprite 26x26 dan teks penjelasan. */
    private JPanel createSpriteRow(
            String assetKey,
            String text) {

        JPanel row = new JPanel(
                new BorderLayout(10, 0)
        );

        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(
                new Dimension(Integer.MAX_VALUE, 32)
        );

        BufferedImage img = assets.get(assetKey);

        JLabel iconLabel = new JLabel();

        if (img != null) {
            iconLabel.setIcon(new ImageIcon(
                    img.getScaledInstance(
                            26, 26, Image.SCALE_DEFAULT
                    )
            ));
        }

        JLabel desc = new JLabel(text);
        desc.setFont(assets.bodyFont(18f));
        desc.setForeground(new Color(226, 232, 240));

        row.add(iconLabel, BorderLayout.WEST);
        row.add(desc, BorderLayout.CENTER);

        return row;
    }

    // =========================
    // PIXEL BUTTON - CONTROLS
    // =========================

    /** Helper pembuat tombol aksi bergaya pixel gelap dengan border aksen biru. */
    private JButton createPixelButton(
            String text,
            ActionListener action) {

        JButton btn = new JButton(text);

        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.setPreferredSize(new Dimension(240, 44));
        btn.setMaximumSize(new Dimension(240, 44));

        btn.setFont(assets.titleFont(12f));
        btn.setForeground(Color.WHITE);
        btn.setBackground(CARD_BG);

        btn.setBorder(BorderFactory.createLineBorder(
                BORDER_ACCENT, 2
        ));

        btn.setFocusPainted(false);

        btn.setCursor(Cursor.getPredefinedCursor(
                Cursor.HAND_CURSOR
        ));

        btn.addActionListener(action);

        return btn;
    }

    // =========================
    // START GAME
    // =========================

    /**
     * Menginisialisasi sesi permainan baru dan menjalankan GameLoop pada background thread
     * agar Swing Event Dispatch Thread (EDT) tidak terblokir (UI tetap responsif).
     */
    private void startGame() {
        GameWorld world = new GameWorld(mapPath);

        // Muat dan validasi file peta; tampilkan dialog error jika peta rusak/tidak ditemukan
        try {
            world.initialize();

        } catch (IllegalStateException ex) {
            JOptionPane.showMessageDialog(
                    frame,
                    ex.getMessage(),
                    "Map Error",
                    JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        // Siapkan penghubung input (SwingInputHandler) dan view (GamePanel)
        SwingInputHandler input = new SwingInputHandler();

        var map = world.getCurrentMap();

        GamePanel panel = new GamePanel(
                assets,
                map.getWidth(),
                map.getHeight()
        );

        panel.addKeyListener(input); // Daftarkan listener keyboard ke kanvas permainan

        // Ganti tampilan window dari menu ke layar gameplay
        frame.setContentPane(panel);
        frame.pack();
        frame.setLocationRelativeTo(null);

        // Minta fokus keyboard pada EDT setelah panel terpasang agar input langsung terbaca
        SwingUtilities.invokeLater(
                panel::requestFocusInWindow
        );

        // Rakit GameLoop (DIP: menerima world, CommandSource, dan Renderer)
        GameLoop loop = new GameLoop(
                world, input, panel
        );

        this.activeLoop = loop;

        // Jalankan loop simulasi permainan di thread terpisah ("GameLoop-GUI")
        Thread loopThread = new Thread(() -> {
            loop.run(); // Berjalan terus hingga pemain memilih QUIT_TO_MENU atau window ditutup

            // Setelah loop berhenti, kembalikan kontrol UI ke Swing EDT dengan invokeLater
            SwingUtilities.invokeLater(() -> {
                // Jika loop berhenti karena RuntimeException, tampilkan pesan error ke pengguna
                if (loop.getFailure() != null) {
                    JOptionPane.showMessageDialog(
                            frame,
                            String.valueOf(loop.getFailure()),
                            "Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                }

                activeLoop = null;
                showMenu(); // Kembali ke layar menu utama
            });

        }, "GameLoop-GUI");

        // Tandai sebagai daemon thread agar JVM otomatis menutupnya jika aplikasi keluar
        loopThread.setDaemon(true);
        loopThread.start();
    }

    // =========================
    // ASSET DIRECTORY
    // =========================

    /** Menentukan folder aset: dari argumen ke-2, folder "assets/", atau fallback "Asset/". */
    private static Path resolveAssetDir(String[] args) {
        if (args.length > 1) {
            return Path.of(args[1]);
        }

        if (Files.isDirectory(Path.of("assets"))) {
            return Path.of("assets");
        }

        return Path.of("Asset");
    }

    public static void main(String[] args) {
        Path map = Path.of(
                args.length > 0
                        ? args[0]
                        : DEFAULT_MAP
        );

        Path assetDir = resolveAssetDir(args);

        // Sesuai aturan Swing: seluruh pembuatan komponen UI harus dimulai di Event Dispatch Thread
        SwingUtilities.invokeLater(
                () -> new GuiMain(map, assetDir)
        );
    }

    // =========================
    // BACKGROUND PANEL
    // =========================

    // Ukuran kanvas standar layar cover (14 * 48 = 672, 10 * 48 + 64 = 544)
    private static final Dimension SCREEN_SIZE =
            new Dimension(672, 544);

    /**
     * Inner class panel kustom untuk menampilkan gambar cover penuh sekaligus menumpangkan
     * komponen overlay (kontainer tombol) pada posisi vertikal proporsional tertentu.
     */
    private static final class BackgroundPanel extends JPanel {

        private final BufferedImage background;

        private Component overlay;
        private float overlayCenterY = 0.5f;

        private BackgroundPanel(BufferedImage background) {
            this.background = background;

            setLayout(null); // Menggunakan posisi absolut yang dihitung manual di doLayout()
            setPreferredSize(SCREEN_SIZE);
        }

        /** Memasang komponen overlay baru dan menentukan titik pusat vertikalnya (0.0 - 1.0). */
        public void setOverlay(
                Component component,
                float centerY) {

            if (overlay != null) {
                remove(overlay);
            }

            overlay = component;
            overlayCenterY = centerY;

            add(overlay);

            revalidate();
            repaint();
        }

        /** Menghitung koordinat (x, y) agar overlay berada tepat di tengah horizontal & centerY vertikal. */
        @Override
        public void doLayout() {
            if (overlay == null) {
                return;
            }

            Dimension size = overlay.getPreferredSize();

            int x = (getWidth() - size.width) / 2;

            int y = Math.round(
                    getHeight() * overlayCenterY
                            - size.height / 2f
            );

            overlay.setBounds(
                    x, y, size.width, size.height
            );
        }

        /** Menggambar gambar latar belakang memenuhi seluruh ukuran panel. */
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            if (background == null) {
                return;
            }

            Graphics2D g2 = (Graphics2D) g.create();

            // Gunakan bilinear interpolation agar gambar title screen terlihat halus
            g2.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );

            g2.drawImage(
                    background,
                    0, 0,
                    getWidth(), getHeight(),
                    this
            );

            g2.dispose();
        }
    }
}