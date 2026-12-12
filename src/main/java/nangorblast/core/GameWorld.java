package nangorblast.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;

import nangorblast.bomb.Bomb;
import nangorblast.bomb.Explosion;
import nangorblast.enemy.Enemy;
import nangorblast.enemy.EnemyFactory;
import nangorblast.enemy.boss.Boss;
import nangorblast.map.Map;
import nangorblast.player.Player;
import nangorblast.powerup.PowerUp;
import nangorblast.powerup.PowerUpFactory;
import nangorblast.powerup.PowerUpType;

/**
 * Pusat state permainan (Model pada arsitektur MVC, F00.1).
 * Seluruh mutasi state hanya dijalankan dari thread GameLoop sehingga aman dari race condition.
 * Modul lain (Player, Bomb, Enemy, PowerUp) berinteraksi dengan dunia melalui method publik di sini.
 */
public class GameWorld implements Updatable {
    public static final double GAME_DURATION = 300.0; // Durasi permainan standar: 300 detik (5 menit)

    private final Path mapPath;                       // Path ke file konfigurasi map (mis. config/blue_resort.txt)
    private final RandomGenerator random = new Random();
    private Map currentMap;                           // Peta aktif beserta grid, block, water tile, switch, dan gate
    private Player player;                            // Objek pemain utama (Deeper)
    private Score score = new Score();                // Pengelola skor pemain
    private double timer;                             // Sisa waktu permainan (dalam detik)
    private GameState gameState = GameState.MENU;     // Status permainan saat ini

    // Koleksi generik type-safe untuk menyimpan seluruh entitas dinamis (Bomb, Explosion, Enemy, PowerUp)
    private final EntityList<GameEntity> entities = new EntityList<>();

    public GameWorld(Path mapPath) {
        this.mapPath = mapPath;
    }

    // ------------------------------------------------------------ siklus hidup

    /**
     * F00: Membangun/mereset dunia permainan dari nol.
     * @throws IllegalStateException jika file map gagal dibaca atau tidak lolos MapValidator.
     */
    public void initialize() {
        try {
            currentMap = Map.loadFromFile(mapPath); // Muat & validasi struktur map
        } catch (IOException e) {
            throw new IllegalStateException("Gagal memuat map: " + mapPath + ": " + e.getMessage(), e);
        }

        // Inisialisasi ulang Player, Score, daftar entitas, timer, dan status PLAYING
        player = new Player(currentMap.getPlayerSpawn());
        score = new Score();
        entities.clear();
        timer = GAME_DURATION;
        gameState = GameState.PLAYING;

        // Buat dan masukkan 5 Normal Enemy + 1 Boss Leviathan ke dalam dunia lewat EnemyFactory
        for (Enemy enemy : EnemyFactory.createAll(this, currentMap)) {
            entities.add(enemy);
        }

        // Tempatkan 1 item Remote Detonator pada tile yang dijamin bisa dijangkau pemain (F06.3)
        PowerUpFactory.findGuaranteedRemoteTile(currentMap)
                .ifPresent(pos -> entities.add(PowerUpFactory.create(PowerUpType.REMOTE_DETONATOR, pos)));

        // Sinkronkan posisi entitas awal dengan map (untuk status Gate)
        refreshMapOccupancy();
    }

    /** F00.4: Mengulang permainan dengan membangun ulang seluruh state awal. */
    public void restart() {
        initialize();
    }

    /**
     * Siklus update utama setiap tick:
     * 1. Kurangi timer
     * 2. Update map, pergerakan pemain, dan seluruh entitas (Bomb, Explosion, Enemy, Boss)
     * 3. Proses interaksi (ledakan berantai, damage, kontak musuh, ambil power-up)
     * 4. Bersihkan entitas mati/nonaktif dan cek respawn pemain
     */
    @Override
    public void update(double deltaTime) {
        if (gameState != GameState.PLAYING) {
            return;
        }
        updateTimer(deltaTime);
        refreshMapOccupancy();
        currentMap.update(deltaTime);
        player.update(deltaTime);               // Update timer kebal (invulnerability) pemain
        player.updateMovement(deltaTime, this); // Terapkan input gerakan yang tertahan
        entities.updateAll(deltaTime);          // Update fuse bom, durasi ledakan, AI musuh, dan serangan boss
        refreshMapOccupancy();
        currentMap.update(0.0);                 // Cek ulang Gate jika ada musuh/bom yang berpindah

        updateInteractions();                   // Proses semua tabrakan, ledakan, dan drop item
        entities.removeInactive();              // Hapus entitas yang sudah nonaktif (musuh mati, bom meledak, dll.)
        player.tryRespawn(this);                // Hidupkan kembali pemain di titik aman jika masih punya nyawa
        refreshMapOccupancy();
        currentMap.update(0.0);
    }

    /** Mengurangi sisa waktu permainan tanpa pernah turun di bawah 0. */
    public void updateTimer(double deltaTime) {
        timer = Math.max(0.0, timer - deltaTime);
    }

    /** Mengembalikan sisa waktu dibulatkan ke atas (agar 0.1 detik tetap tampil 1 detik). */
    public int getRemainingSeconds() {
        return (int) Math.ceil(timer);
    }

    // ------------------------------------------------------------ akhir permainan

    /** Transisi ke kondisi MENANG: tambahkan bonus nyawa & sisa waktu ke skor akhir. */
    public void onWin() {
        if (gameState != GameState.PLAYING) {
            return;
        }
        score.applyWinBonus(player.getLives(), getRemainingSeconds());
        gameState = GameState.WIN;
    }

    /** Transisi ke kondisi KALAH (tanpa bonus skor akhir). */
    public void onLose() {
        if (gameState != GameState.PLAYING) {
            return;
        }
        gameState = GameState.LOSE;
    }

    /** Mengecek apakah pemain sedang hidup dan berdiri tepat di tile pintu keluar (Exit). */
    public boolean isPlayerOnExit() {
        return !player.isRespawning()
                && player.getPosition().equals(currentMap.getExitPosition());
    }

    /** Mengecek apakah seluruh musuh (baik Normal Enemy maupun Boss) sudah dikalahkan (F09.4). */
    public boolean allBossesDefeated() {
        return entities.snapshot().stream()
                .noneMatch(entity -> entity instanceof Enemy && entity.isActive());
    }

    // ------------------------------------------------------------ untuk P2/P3/P4

    /** Mendaftarkan entitas baru (mis. Bomb yang baru dipasang atau Explosion) ke dunia. */
    public void addEntity(GameEntity entity) {
        entities.add(entity);
        refreshMapOccupancy();
        currentMap.update(0.0);
    }

    /** Menambahkan poin ke skor pemain saat berhasil mengalahkan musuh/boss. */
    public void addScore(int points) {
        score.addPoints(points);
    }

    /** Mengecek apakah suatu tile sedang ditempati oleh Player atau entitas aktif lainnya. */
    public boolean isOccupied(Position position) {
        boolean occupiedByPlayer = player.getLives() > 0
                && !player.isRespawning()
                && player.getPosition().equals(position);
        return occupiedByPlayer || !getEntitiesAt(position).isEmpty();
    }

    /** Mengambil daftar semua entitas aktif yang berada di koordinat tile tertentu. */
    public List<GameEntity> getEntitiesAt(Position position) {
        return entities.findAt(position);
    }

    /** Mengecek apakah Player boleh melangkah ke suatu tile (bukan tembok/gate tertutup/bom/musuh). */
    public boolean canPlayerEnter(Position position) {
        return currentMap.isWalkable(position)
            && getEntitiesAt(position).stream()
                    .noneMatch(GameEntity::blocksPlayerMovement);
    }

    /**
     * Mencari tile kosong terdekat dari titik spawn awal (berdasarkan jarak Manhattan)
     * untuk menempatkan pemain saat respawn agar tidak langsung tertimpa musuh/bom.
     */
    public Optional<Position> findRespawnTile(Position spawn) {
        Position nearest = null;
        int nearestDistance = Integer.MAX_VALUE;

        for (int y = 0; y < currentMap.getHeight(); y++) {
            for (int x = 0; x < currentMap.getWidth(); x++) {
                Position candidate = new Position(x, y);
                int distance = Math.abs(x - spawn.x()) + Math.abs(y - spawn.y());

                if (distance < nearestDistance
                        && currentMap.isWalkable(candidate)
                        && getEntitiesAt(candidate).isEmpty()) {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
        }

        return Optional.ofNullable(nearest);
    }

    /** Dipanggil setiap kali Player berpindah tile (mis. untuk mengaktifkan Switch pembuka/penutup Gate). */
    public void onPlayerPositionChanged() {
        refreshMapOccupancy();
        currentMap.onPlayerEnteredTile(player.getPosition());
        currentMap.update(0.0);
    }

    /** Dipanggil setelah Player muncul kembali (respawn) di peta. */
    public void onPlayerRespawned() {
        refreshMapOccupancy();
        currentMap.onPlayerRespawned(player.getPosition());
        currentMap.update(0.0);
    }

    /**
     * Memberi tahu Map tile mana saja yang sedang ditempati objek fisik (Player, Bomb, Enemy).
     * Digunakan Map agar Gate tidak menutup menjepit entitas yang masih berdiri di atasnya.
     */
    private void refreshMapOccupancy() {
        Set<Position> positions = new HashSet<>();
        if (player.getLives() > 0 && !player.isRespawning()) {
            positions.add(player.getPosition());
        }
        // PowerUp dan Explosion tidak dianggap penghalang penutupan Gate
        for (GameEntity entity : entities.snapshot()) {
            if (!entity.isActive()) {
                continue;
            }
            if (entity instanceof Bomb || entity instanceof Enemy) {
                positions.add(entity.getPosition());
            }
        }
        currentMap.setOccupiedPositions(positions);
    }

    /**
     * Mengelola seluruh interaksi antar-entitas dalam satu tick:
     * ledakan bom (termasuk reaksi berantai), kemunculan Power-Up, damage ledakan,
     * tabrakan pemain dengan musuh, dan pengambilan Power-Up.
     */
    private void updateInteractions() {
        // 1. Pisahkan snapshot entitas aktif ke daftar spesifik agar mudah diproses
        List<Bomb> bombs = new ArrayList<>();
        List<Explosion> explosions = new ArrayList<>();
        List<Enemy> enemies = new ArrayList<>();
        List<PowerUp> powerUps = new ArrayList<>();

        for (GameEntity entity : entities.snapshot()) {
            if (!entity.isActive()) {
                continue;
            }
            if (entity instanceof Bomb bomb) {
                bombs.add(bomb);
            } else if (entity instanceof Explosion explosion) {
                explosions.add(explosion);
            } else if (entity instanceof Enemy enemy) {
                enemies.add(enemy);
            } else if (entity instanceof PowerUp powerUp) {
                powerUps.add(powerUp);
            }
        }

        // 2. Kumpulkan semua bom yang sumbunya habis atau terkena ledakan yang sudah aktif
        ArrayDeque<Bomb> pending = new ArrayDeque<>();

        for (Bomb bomb : bombs) {
            if (explosions.stream().anyMatch(blast -> blast.hits(bomb.getPosition()))) {
                bomb.trigger(); // Picu bom agar segera meledak
            }

            if (bomb.isReadyToDetonate()) {
                pending.addLast(bomb);
            }
        }

        // 3. Proses ledakan berantai (Chain Reaction) menggunakan antrean BFS (ArrayDeque)
        while (!pending.isEmpty()) {
            Bomb bomb = pending.removeFirst();
            Explosion explosion = bomb.detonate();
            if (explosion == null) {
                continue;
            }

            // Hitung penyebaran api ledakan 4 arah dan hancurkan DestructibleBlock yang terkena
            explosion.calculateAffectedTiles(currentMap);
            explosions.add(explosion);
            addEntity(explosion);

            // Jika ledakan baru ini mengenai bom lain yang belum meledak, masukkan ke antrean
            for (Bomb other : bombs) {
                if (other.isActive()
                        && !other.isReadyToDetonate()
                        && explosion.hits(other.getPosition())) {
                    other.trigger();
                    pending.addLast(other);
                }
            }
        }

        // 4. Munculkan Power-Up acak pada koordinat DestructibleBlock yang baru saja hancur
        for (Position dropPos : currentMap.collectPowerUpDrops()) {
            addEntity(PowerUpFactory.createRandom(dropPos, random));
        }

        // 5. Terapkan damage dari setiap Explosion aktif ke Player, Normal Enemy, dan Boss
        for (Explosion explosion : explosions) {
            if (explosion.hits(player.getPosition())) {
                // DamageActivation menjamin satu ledakan tidak mengurangi nyawa pemain berkali-kali
                player.takeDamage(explosion.getDamageActivation(), this);
            }
            for (Enemy enemy : enemies) {
                if (enemy.isActive() && explosion.hits(enemy.getPosition())) {
                    // Boss menerima damage sesuai jenis bom (PumpedBomb lebih besar), Normal Enemy selalu 1
                    int damage = (enemy instanceof Boss) ? explosion.getBossDamage() : 1;
                    // takeHit memakai IdentityHashMap agar satu objek Explosion hanya melukai musuh sekali
                    if (enemy.takeHit(explosion, damage) && enemy.isDefeated()) {
                        addScore(enemy.getScoreValue());
                    }
                }
            }
        }

        // 6. Cek kontak fisik Player dengan musuh serta pengambilan Power-Up di tile yang sama
        if (player.getLives() > 0 && !player.isRespawning()) {
            Position playerPos = player.getPosition();
            for (Enemy enemy : enemies) {
                if (enemy.isActive() && enemy.getPosition().equals(playerPos)) {
                    enemy.onContact(player); // Kurangi nyawa pemain jika tidak sedang invulnerable
                }
            }
            for (PowerUp powerUp : powerUps) {
                if (powerUp.isActive() && powerUp.getPosition().equals(playerPos)) {
                    powerUp.collect(player); // Terapkan efek Power-Up (Template Method) lalu nonaktifkan item
                }
            }
        }
    }

    // ------------------------------------------------------------ akses (dibaca Renderer)

    public Path getMapPath() { return mapPath; }
    public Map getCurrentMap() { return currentMap; }
    public Player getPlayer() { return player; }
    public Score getScore() { return score; }
    public GameState getGameState() { return gameState; }
    public void setGameState(GameState state) { this.gameState = state; }
    public List<GameEntity> getEntities() { return entities.snapshot(); }
}