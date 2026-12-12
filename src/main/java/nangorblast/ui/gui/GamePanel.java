package nangorblast.ui.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import javax.swing.JPanel;

import nangorblast.bomb.Bomb;
import nangorblast.bomb.BombType;
import nangorblast.bomb.Explosion;
import nangorblast.bomb.PumpedBomb;
import nangorblast.bomb.RemoteBomb;
import nangorblast.core.Direction;
import nangorblast.core.GameEntity;
import nangorblast.core.GameState;
import nangorblast.core.GameWorld;
import nangorblast.core.Position;
import nangorblast.enemy.Enemy;
import nangorblast.enemy.boss.Boss;
import nangorblast.enemy.boss.BossState;
import nangorblast.map.Map;
import nangorblast.player.Player;
import nangorblast.powerup.PowerUp;
import nangorblast.ui.Renderer;

/**
 * Kanvas utama layar permainan (View pada arsitektur MVC).
 *
 * Penerapan Konsep OOP & Concurrency:
 * - Mewarisi JPanel untuk custom 2D rendering lewat paintComponent().
 * - Mengimplementasikan Renderer (Dependency Inversion Principle): hanya membaca state
 *   dari GameWorld tanpa pernah memodifikasi logika permainan.
 * - Thread-safety: render() dipanggil oleh thread GameLoop, sedangkan paintComponent()
 *   dieksekusi oleh Swing Event Dispatch Thread (EDT); dihubungkan lewat field `volatile`.
 */
public class GamePanel extends JPanel implements Renderer {
    public static final int TILE_SIZE = 48;                // Ukuran 1 tile peta dalam piksel (48x48 px)
    private static final int HUD_HEIGHT = 54;              // Tinggi panel informasi atas (Skor, Nyawa, Waktu, Bom)
    private static final int FOOTER_HEIGHT = 34;           // Tinggi bar petunjuk kontrol di bagian bawah
    private static final long WATER_TRAIL_DURATION_MS = 450L; // Durasi efek jejak air serangan Leviathan (450 ms)

    private final AssetManager assets;
    private final PlayerAnimator playerAnimator = new PlayerAnimator(); // Komposisi: pengatur animasi langkah Player

    // IdentityHashMap membandingkan referensi objek (==) untuk melacak arah hadap tiap instance Enemy
    private final java.util.Map<Object, Position> enemyPrevPos = new IdentityHashMap<>();
    private final java.util.Map<Object, Direction> enemyFacing = new IdentityHashMap<>();

    // Menyimpan timestamp kapan suatu tile terkena serangan air agar bisa digambar efek pudar (fade-out)
    private final java.util.Map<Position, Long> waterTrailTimestamps = new HashMap<>();

    // Pre-allocated Font agar tidak membuat objek Font baru di setiap frame paintComponent()
    private final Font hudFont;
    private final Font widgetTitleFont;
    private final Font widgetDetailFont;
    private final Font footerFont;
    private final Font overlayTitleFont;
    private final Font overlayHintFont;

    // volatile menjamin referensi GameWorld terbaru langsung terlihat oleh Swing EDT saat repaint()
    private volatile GameWorld currentWorld;

    public GamePanel(AssetManager assets, int mapWidth, int mapHeight) {
        this.assets = assets;
        this.hudFont = assets.titleFont(10f);
        this.widgetTitleFont = assets.titleFont(8f);
        this.widgetDetailFont = assets.bodyFont(18f);
        this.footerFont = assets.bodyFont(20f);
        this.overlayTitleFont = assets.titleFont(20f);
        this.overlayHintFont = assets.bodyFont(22f);

        // Hitung dimensi total kanvas: lebar peta x 48 px, tinggi peta x 48 px + HUD atas + Footer bawah
        setPreferredSize(new Dimension(
                mapWidth * TILE_SIZE,
                mapHeight * TILE_SIZE + HUD_HEIGHT + FOOTER_HEIGHT
        ));
        setBackground(new Color(15, 23, 42));
        setDoubleBuffered(true); // Aktifkan double buffering untuk mencegah layar berkedip (flickering)
        setFocusable(true);      // Wajib true agar panel ini dapat menerima fokus input keyboard
    }

    /** Dipanggil oleh GameLoop pada akhir setiap tick untuk memicu penggambaran ulang layar. */
    @Override
    public void render(GameWorld world) {
        this.currentWorld = world;
        repaint(); // Menjadwalkan pemanggilan paintComponent() secara asinkron di Swing EDT
    }

    /**
     * Metode utama rendering Swing: menggambar seluruh lapisan (layer) permainan secara berurutan
     * dari lapisan paling belakang (lantai map) hingga lapisan paling depan (overlay status).
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        GameWorld world = this.currentWorld;
        if (world == null || world.getCurrentMap() == null) return;

        long now = System.currentTimeMillis();
        Graphics2D g2 = (Graphics2D) g.create();

        // Gunakan Nearest-Neighbor interpolation agar sprite pixel-art tetap tajam saat diperbesar ke 48x48
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

        // Kelompokkan entitas aktif berdasarkan tipenya agar mudah digambar sesuai urutan layer (Z-order)
        List<Bomb> bombs = new ArrayList<>();
        List<Explosion> explosions = new ArrayList<>();
        List<PowerUp> powerUps = new ArrayList<>();
        List<Enemy> enemies = new ArrayList<>();
        List<Boss> bosses = new ArrayList<>();

        for (GameEntity entity : world.getEntities()) {
            if (!entity.isActive()) continue;
            if (entity instanceof Bomb b) {
                bombs.add(b);
            } else if (entity instanceof Explosion ex) {
                explosions.add(ex);
            } else if (entity instanceof PowerUp pu) {
                powerUps.add(pu);
            } else if (entity instanceof Boss boss) {
                bosses.add(boss);
                enemies.add(boss); // Boss juga masuk daftar enemies agar ikut dirender di layer musuh
            } else if (entity instanceof Enemy enemy) {
                enemies.add(enemy);
            }
        }

        // Catat tile yang sedang diserang Leviathan untuk efek jejak air memudar (water trail)
        if (bosses.isEmpty()) {
            waterTrailTimestamps.clear();
        } else {
            for (Boss boss : bosses) {
                if (boss.getState() == BossState.ATTACKING) {
                    for (Position p : boss.getActiveAttackTiles()) {
                        waterTrailTimestamps.put(p, now);
                    }
                }
            }
        }

        // 1. Gambar HUD bagian atas (y = 0..54)
        drawTopHud(g2, world);

        // 2. Geser titik asal koordinat (0,0) ke bawah HUD agar koordinat grid map mulai dari y = 0
        g2.translate(0, HUD_HEIGHT);
        drawMapBase(g2, world.getCurrentMap());        // Layer 1: Lantai, air, tembok, gate, switch, exit
        drawWaterTrails(g2, now);                      // Layer 2: Jejak air sisa serangan boss
        drawBossWarnings(g2, bosses, now);             // Layer 3: Tanda peringatan '!' sebelum boss menyerang
        drawPowerUps(g2, powerUps, now);               // Layer 4: Item Power-Up (animasi naik-turun)
        drawBombs(g2, bombs, now);                     // Layer 5: Bom aktif (animasi berdenyut)
        drawEnemies(g2, enemies, now);                 // Layer 6: Normal Enemy & Boss + HP bar
        drawPlayer(g2, world.getPlayer(), now);        // Layer 7: Karakter Player
        drawBossAttacks(g2, bosses);                   // Layer 8: Gelombang serangan aktif Boss
        drawExplosions(g2, world.getCurrentMap(), explosions); // Layer 9: Efek api ledakan (paling atas di arena)
        g2.translate(0, -HUD_HEIGHT);                  // Kembalikan titik asal koordinat ke (0,0) layar

        // 3. Gambar bar kontrol di bagian bawah dan layar overlay jika PAUSED / WIN / LOSE
        drawBottomControls(g2);
        drawStateOverlay(g2, world);
        g2.dispose(); // Bebaskan resource grafis sementara
    }

    // ------------------------------------------------------------ Top HUD (Skor, Ikon Hati, Waktu + Widget Bom)

    /** Menggambar panel status di bagian atas layar: Skor, ikon nyawa, timer, dan kartu bom aktif. */
    private void drawTopHud(Graphics2D g2, GameWorld world) {
        g2.setColor(new Color(15, 23, 42));
        g2.fillRect(0, 0, getWidth(), HUD_HEIGHT);

        // Garis pemisah tipis antara HUD atas dan area peta
        g2.setColor(new Color(30, 41, 59));
        g2.drawLine(0, HUD_HEIGHT - 1, getWidth(), HUD_HEIGHT - 1);

        g2.setFont(hudFont);
        g2.setColor(Color.WHITE);
        int textY = 32;
        int cursorX = 14;

        // 1. Tampilkan skor 4 digit dengan leading zero (mis. "SKOR 0300")
        String scoreText = String.format("SKOR %04d", world.getScore().getValue());
        g2.drawString(scoreText, cursorX, textY);
        cursorX += g2.getFontMetrics().stringWidth(scoreText) + 14;

        // 2. Tampilkan deretan ikon hati sesuai jumlah nyawa pemain yang tersisa
        int lives = Math.max(0, world.getPlayer().getLives());
        BufferedImage heartImg = assets.get("powerUp_heart.png");
        int heartSize = 20;
        int heartY = (HUD_HEIGHT - heartSize) / 2;
        for (int i = 0; i < lives; i++) {
            if (heartImg != null) {
                g2.drawImage(heartImg, cursorX, heartY, heartSize, heartSize, null);
            }
            cursorX += heartSize + 3;
        }
        cursorX += 11;

        // 3. Tampilkan sisa waktu format MM:SS; berubah merah jika sisa waktu <= 30 detik
        int sec = world.getRemainingSeconds();
        String timeText = String.format("%02d:%02d", sec / 60, sec % 60);
        g2.setColor(sec <= 30 ? new Color(248, 113, 113) : new Color(226, 232, 240));
        g2.drawString(timeText, cursorX, textY);

        // 4. Gambar kartu indikator jenis bom aktif di pojok kanan atas
        drawActiveBombWidget(g2, world.getPlayer());
    }

    /** Menggambar kartu informasi jenis bom yang sedang dipilih beserta sisa slot dan jangkauan ledakan. */
    private void drawActiveBombWidget(Graphics2D g2, Player player) {
        BombType selected = player.getSelectedBombType();
        boolean remoteUnlocked = player.isRemoteUnlocked();

        String iconKey;
        String title;
        String detail;
        Color accentColor;

        // Sesuaikan ikon, teks informasi, dan warna aksen berdasarkan jenis bom yang dipilih pemain
        switch (selected) {
            case PUMPED -> {
                iconKey = "bomb_pumped.png";
                title = "[2] PUMPED";
                detail = String.format("Slot %d/%d • Range %d (+1)",
                        player.getActiveBombs(), player.getBombCapacity(), player.getBlastRange() + 1);
                accentColor = new Color(251, 146, 60);
            }
            case REMOTE -> {
                iconKey = "bomb_remote.png";
                if (remoteUnlocked) {
                    title = "[3] REMOTE";
                    detail = String.format("Slot %d/%d • [E] Detonasi",
                            player.getActiveBombs(), player.getBombCapacity());
                    accentColor = new Color(52, 211, 153);
                } else {
                    title = "[3] TERKUNCI";
                    detail = "Ambil item Remote dulu";
                    accentColor = new Color(148, 163, 184);
                }
            }
            default -> {
                iconKey = "bomb_normal.png";
                title = "[1] NORMAL";
                detail = String.format("Slot %d/%d • Range %d",
                        player.getActiveBombs(), player.getBombCapacity(), player.getBlastRange());
                accentColor = new Color(56, 189, 248);
            }
        }

        // Hitung lebar kartu secara dinamis berdasarkan panjang teks terlebar
        int titleW = g2.getFontMetrics(widgetTitleFont).stringWidth(title);
        int detailW = g2.getFontMetrics(widgetDetailFont).stringWidth(detail);
        int textBlockW = Math.max(titleW, detailW);

        int iconBoxSize = 32;
        int padX = 9;
        int gap = 8;
        int cardW = padX + iconBoxSize + gap + textBlockW + padX;
        int cardH = 40;
        int cardX = getWidth() - cardW - 12;
        int cardY = (HUD_HEIGHT - cardH) / 2;

        // Gambar latar belakang & bingkai kartu membulat (rounded rectangle)
        g2.setColor(new Color(30, 41, 59));
        g2.fillRoundRect(cardX, cardY, cardW, cardH, 8, 8);
        g2.setColor(accentColor);
        g2.drawRoundRect(cardX, cardY, cardW, cardH, 8, 8);

        // Kotak tempat ikon bom di sebelah kiri kartu
        int iconBoxX = cardX + padX;
        int iconBoxY = cardY + (cardH - iconBoxSize) / 2;
        g2.setColor(new Color(15, 23, 42));
        g2.fillRoundRect(iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, 6, 6);

        // Gambar ikon bom; jika Remote Bomb belum terbuka, tampilkan transparan (alpha 35%)
        BufferedImage icon = assets.get(iconKey);
        if (icon != null) {
            Composite prev = g2.getComposite();
            if (selected == BombType.REMOTE && !remoteUnlocked) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
            }
            g2.drawImage(icon, iconBoxX + 3, iconBoxY + 3, iconBoxSize - 6, iconBoxSize - 6, null);
            g2.setComposite(prev);
        }

        // Gambar teks judul dan detail bom di sebelah kanan ikon
        int textX = iconBoxX + iconBoxSize + gap;
        g2.setFont(widgetTitleFont);
        g2.setColor(accentColor);
        g2.drawString(title, textX, cardY + 16);

        g2.setFont(widgetDetailFont);
        g2.setColor(new Color(226, 232, 240));
        g2.drawString(detail, textX, cardY + 33);
    }

    // ------------------------------------------------------------ Bottom Bar (4 Aksi Utama)

    /** Menggambar bar panduan tombol aksi utama di bagian paling bawah layar. */
    private void drawBottomControls(Graphics2D g2) {
        int mapBottom = getHeight() - FOOTER_HEIGHT;

        g2.setColor(new Color(15, 23, 42));
        g2.fillRect(0, mapBottom, getWidth(), FOOTER_HEIGHT);

        g2.setColor(new Color(30, 41, 59));
        g2.drawLine(0, mapBottom, getWidth(), mapBottom);

        g2.setFont(footerFont);
        g2.setColor(new Color(226, 232, 240));
        String controls = "[Spasi] Pasang Bom   |   [E] Detonasi   |   [1/2/3] Ganti Bom   |   [P] Jeda";
        drawCentered(g2, controls, mapBottom + 23);
    }

    // ------------------------------------------------------------ Layer Map & Serangan Air

    /** Menggambar grid dasar peta (lantai atau air) beserta objek statis di atasnya (tembok/gate/switch/exit). */
    private void drawMapBase(Graphics2D g2, Map map) {
        for (int y = 0; y < map.getHeight(); y++) {
            for (int x = 0; x < map.getWidth(); x++) {
                Position p = new Position(x, y);
                int px = x * TILE_SIZE;
                int py = y * TILE_SIZE;
                char sym = map.getSymbol(p);

                // Gambar tile dasar terlebih dahulu: Water Tile ('W') atau lantai biasa ('floor.png')
                BufferedImage base = (sym == 'W') ? assets.get("water_tile.png") : assets.get("floor.png");
                if (base != null) {
                    g2.drawImage(base, px, py, TILE_SIZE, TILE_SIZE, null);
                }

                // Gambar objek lingkungan di atas lantai berdasarkan simbol peta
                BufferedImage tileImg = switch (sym) {
                    case '#' -> assets.get("block_indestructible.png");
                    case 'D' -> assets.get("block_destructible.png");
                    case 'G' -> assets.get("gate_closed.png");
                    case 'g' -> assets.get("gate_open.png");
                    case 'S' -> assets.get("switch.png");
                    case 'X' -> assets.get("exit.png");
                    default -> null;
                };
                if (tileImg != null) {
                    g2.drawImage(tileImg, px, py, TILE_SIZE, TILE_SIZE, null);
                }
            }
        }
    }

    /** Menggambar efek jejak air biru yang perlahan memudar (fade-out) setelah serangan Leviathan selesai. */
    private void drawWaterTrails(Graphics2D g2, long now) {
        if (waterTrailTimestamps.isEmpty()) return;

        Iterator<java.util.Map.Entry<Position, Long>> it = waterTrailTimestamps.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<Position, Long> entry = it.next();
            long age = now - entry.getValue();
            if (age >= WATER_TRAIL_DURATION_MS) {
                it.remove(); // Hapus jejak yang sudah melewati durasi 450 ms
                continue;
            }

            // Hitung faktor transparansi (1.0 saat baru muncul -> 0.0 saat hampir hilang)
            double fade = 1.0 - ((double) age / WATER_TRAIL_DURATION_MS);
            Position p = entry.getKey();
            int px = p.x() * TILE_SIZE;
            int py = p.y() * TILE_SIZE;

            int outerAlpha = (int) Math.round(150 * fade);
            int innerAlpha = (int) Math.round(95 * fade);

            g2.setColor(new Color(14, 165, 233, outerAlpha));
            g2.fillRect(px, py, TILE_SIZE, TILE_SIZE);

            g2.setColor(new Color(186, 230, 253, innerAlpha));
            g2.fillRect(px + 4, py + 4, TILE_SIZE - 8, TILE_SIZE - 8);
        }
    }

    /** Menggambar ikon tanda seru '!' berkedip pada tile yang menjadi target serangan Boss (fase WARNING). */
    private void drawBossWarnings(Graphics2D g2, List<Boss> bosses, long now) {
        if (bosses.isEmpty()) return;

        // Osilasi alpha sinusoidal untuk efek kedip peringatan bahaya
        float alpha = (float) (0.50 + 0.45 * Math.abs(Math.sin(now / 120.0)));
        Composite prev = g2.getComposite();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));

        BufferedImage warningImg = assets.get("warning.png");
        for (Boss boss : bosses) {
            if (boss.getState() != BossState.WARNING) continue;
            for (Position p : boss.getWarningTiles()) {
                drawAt(g2, warningImg, p);
            }
        }
        g2.setComposite(prev);
    }

    /** Menggambar gelombang air aktif saat Boss berada pada state ATTACKING. */
    private void drawBossAttacks(Graphics2D g2, List<Boss> bosses) {
        if (bosses.isEmpty()) return;

        BufferedImage waveImg = assets.get("wave.png");
        for (Boss boss : bosses) {
            if (boss.getState() != BossState.ATTACKING) continue;
            for (Position p : boss.getActiveAttackTiles()) {
                int px = p.x() * TILE_SIZE;
                int py = p.y() * TILE_SIZE;

                g2.setColor(new Color(2, 132, 199, 185));
                g2.fillRect(px, py, TILE_SIZE, TILE_SIZE);
                g2.setColor(new Color(125, 211, 252, 190));
                g2.drawRect(px + 1, py + 1, TILE_SIZE - 3, TILE_SIZE - 3);

                if (waveImg != null) {
                    g2.drawImage(waveImg, px, py, TILE_SIZE, TILE_SIZE, null);
                }
            }
        }
    }

    /** Menggambar sprite ledakan pada setiap tile yang masuk dalam jangkauan Explosion aktif. */
    private void drawExplosions(Graphics2D g2, Map map, List<Explosion> explosions) {
        if (explosions.isEmpty()) return;

        BufferedImage explosionImg = assets.get("explosion.png");
        for (int y = 0; y < map.getHeight(); y++) {
            for (int x = 0; x < map.getWidth(); x++) {
                Position p = new Position(x, y);
                for (Explosion ex : explosions) {
                    if (ex.hits(p)) {
                        drawAt(g2, explosionImg, p);
                        break; // Cukup gambar satu sprite ledakan per tile walau dua ledakan bertumpuk
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ Layer PowerUp, Bom, Musuh, Player

    /** Menggambar item Power-Up di arena dengan efek animasi melayang naik-turun (±2 px). */
    private void drawPowerUps(Graphics2D g2, List<PowerUp> powerUps, long now) {
        int bobOffset = (int) Math.round(Math.sin(now / 220.0) * 2.0);
        for (PowerUp pu : powerUps) {
            BufferedImage img = resolvePowerUpSprite(pu);
            Position p = pu.getPosition();
            if (img != null && p != null) {
                g2.drawImage(img, p.x() * TILE_SIZE, p.y() * TILE_SIZE + bobOffset, TILE_SIZE, TILE_SIZE, null);
            }
        }
    }

    /** Memetakan objek PowerUp ke file sprite ikon yang sesuai berdasarkan tipe/nama kelasnya. */
    private BufferedImage resolvePowerUpSprite(PowerUp pu) {
        String key = (pu.getType() + " " + pu.getClass().getSimpleName()).toUpperCase(Locale.ROOT);
        if (key.contains("FIRE") || key.contains("FLAME") || key.contains("RANGE")) {
            return assets.get("powerUp_fire.png");
        }
        if (key.contains("REMOTE")) {
            return assets.get("powerUp_remote.png");
        }
        if (key.contains("SPEED") || key.contains("SHOE") || key.contains("BOOT")) {
            return assets.get("powerUp_speed.png");
        }
        if (key.contains("HEART") || key.contains("LIFE") || key.contains("LIVE") || key.contains("HEALTH")) {
            return assets.get("powerUp_heart.png");
        }
        return assets.get("powerUp_bomb.png");
    }

    /** Menggambar semua bom aktif dengan animasi skala berdenyut (skala 92% - 100%). */
    private void drawBombs(Graphics2D g2, List<Bomb> bombs, long now) {
        double pulse = 0.92 + 0.08 * Math.sin(now / 110.0);
        for (Bomb b : bombs) {
            BufferedImage img = (b instanceof RemoteBomb) ? assets.get("bomb_remote.png")
                    : (b instanceof PumpedBomb) ? assets.get("bomb_pumped.png")
                    : assets.get("bomb_normal.png");
            drawScaledAt(g2, img, b.getPosition(), pulse);
        }
    }

    /** Menggambar Normal Enemy (menghadap sesuai arah gerak) dan Boss Leviathan beserta aura rentan & HP bar. */
    private void drawEnemies(Graphics2D g2, List<Enemy> enemies, long now) {
        boolean vulnPulse = (now / 140) % 2 == 0; // Kedipan setiap 140 ms saat Boss rentan diserang

        for (Enemy enemy : enemies) {
            Position pos = enemy.getPosition();
            if (enemy instanceof Boss boss) {
                // Jika Boss sedang vulnerable, gambar aura lingkaran kuning berkedip di belakangnya
                if (boss.isVulnerable() && vulnPulse) {
                    g2.setColor(new Color(250, 204, 21, 105));
                    g2.fillOval(pos.x() * TILE_SIZE + 2, pos.y() * TILE_SIZE + 2, TILE_SIZE - 4, TILE_SIZE - 4);
                }
                drawAt(g2, assets.get("bos/leviathan.png"), pos);
                drawFloatingBossHpBar(g2, boss);
            } else {
                Direction dir = trackDirection(enemy, pos);
                drawAt(g2, assets.getEnemySprite(dir), pos);
            }
        }
    }

    /** Menggambar bar darah (HP) melayang tepat di atas sprite Boss (kuning saat vulnerable, merah saat kebal). */
    private void drawFloatingBossHpBar(Graphics2D g2, Boss boss) {
        Position pos = boss.getPosition();
        int barW = TILE_SIZE - 4;
        int barH = 7;
        int bx = pos.x() * TILE_SIZE + 2;
        int by = Math.max(2, pos.y() * TILE_SIZE - 10);

        int maxHp = Math.max(1, boss.getMaxHealth());
        int hp = Math.max(0, boss.getHealth());
        double ratio = Math.min(1.0, (double) hp / maxHp);

        // Latar belakang bar HP
        g2.setColor(new Color(15, 23, 42, 230));
        g2.fillRoundRect(bx - 1, by - 1, barW + 2, barH + 2, 4, 4);

        // Isi bar HP sesuai persentase sisa darah Boss
        g2.setColor(boss.isVulnerable() ? new Color(250, 204, 21) : new Color(239, 68, 68));
        g2.fillRoundRect(bx, by, (int) Math.round(barW * ratio), barH, 3, 3);

        // Garis tepi bar HP
        g2.setColor(new Color(226, 232, 240, 200));
        g2.drawRoundRect(bx - 1, by - 1, barW + 2, barH + 2, 4, 4);
    }

    /** Menggambar karakter Player; menyembunyikan sprite saat respawn atau berkedip ketika invulnerable. */
    private void drawPlayer(Graphics2D g2, Player player, long now) {
        if (player.getLives() <= 0 || player.isRespawning()) {
            return;
        }
        // Efek kedip tiap 100 ms sebagai indikator visual pemain sedang kebal sementara (1,5 detik)
        if (player.isInvulnerable() && (now / 100) % 2 == 0) {
            return;
        }
        BufferedImage sprite = playerAnimator.resolve(player.getPosition(), player.getDirection(), assets);
        drawAt(g2, sprite, player.getPosition());
    }

    // ------------------------------------------------------------ Helpers & Overlay

    /** Menyimpulkan arah hadap musuh berdasarkan selisih koordinat tile sebelum dan sesudah bergerak. */
    private Direction trackDirection(Object entity, Position current) {
        Position prev = enemyPrevPos.put(entity, current);
        Direction dir = enemyFacing.getOrDefault(entity, Direction.DOWN);
        if (prev != null && !prev.equals(current)) {
            int dx = current.x() - prev.x();
            int dy = current.y() - prev.y();
            if (dx < 0) dir = Direction.LEFT;
            else if (dx > 0) dir = Direction.RIGHT;
            else if (dy < 0) dir = Direction.UP;
            else if (dy > 0) dir = Direction.DOWN;
            enemyFacing.put(entity, dir);
        }
        return dir;
    }

    /** Helper menggambar sprite ukuran penuh 1 tile (48x48 px) pada koordinat grid `p`. */
    private void drawAt(Graphics2D g2, BufferedImage img, Position p) {
        if (img == null || p == null) return;
        g2.drawImage(img, p.x() * TILE_SIZE, p.y() * TILE_SIZE, TILE_SIZE, TILE_SIZE, null);
    }

    /** Helper menggambar sprite dengan faktor skala `scale` tepat di titik tengah tile `p`. */
    private void drawScaledAt(Graphics2D g2, BufferedImage img, Position p, double scale) {
        if (img == null || p == null) return;
        int size = (int) (TILE_SIZE * scale);
        int offset = (TILE_SIZE - size) / 2;
        g2.drawImage(img, p.x() * TILE_SIZE + offset, p.y() * TILE_SIZE + offset, size, size, null);
    }

    /** Menggambar layar overlay gelap transparan beserta teks status & petunjuk saat PAUSED, WIN, atau LOSE. */
    private void drawStateOverlay(Graphics2D g2, GameWorld world) {
        GameState state = world.getGameState();
        if (state == GameState.PLAYING) return; // Tidak ada overlay saat permainan berlangsung

        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(0, 0, getWidth(), getHeight());

        String title;
        String hint;
        if (state == GameState.PAUSED) {
            title = "JEDA";
            hint = "[C] Lanjut   |   [R] Restart   |   [Q] Menu";
        } else if (state == GameState.WIN) {
            title = "MENANG! SKOR " + world.getScore().getValue();
            hint = "[R] Restart   |   [Q] Menu";
        } else {
            title = "KALAH";
            hint = "[R] Restart   |   [Q] Menu";
        }

        g2.setColor(Color.WHITE);
        g2.setFont(overlayTitleFont);
        drawCentered(g2, title, getHeight() / 2 - 14);
        g2.setFont(overlayHintFont);
        drawCentered(g2, hint, getHeight() / 2 + 24);
    }

    /** Helper menggambar teks tepat di tengah sumbu horizontal layar pada posisi vertikal `y`. */
    private void drawCentered(Graphics2D g2, String text, int y) {
        int x = (getWidth() - g2.getFontMetrics().stringWidth(text)) / 2;
        g2.drawString(text, x, y);
    }
}