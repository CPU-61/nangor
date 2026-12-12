package nangorblast.core;

import nangorblast.bomb.BombType;
import nangorblast.ui.Renderer;

/**
 * Jantung game (mengimplementasikan Runnable agar bisa dijalankan di Thread terpisah dari Swing EDT).
 * Siklus tiap frame: ambil Command -> (jika PLAYING) update(deltaTime) -> cek menang/kalah -> render.
 * Saat PAUSED, update dunia tidak dipanggil, tetapi loop tetap berputar agar tetap bisa
 * menerima input RESUME, RESTART, atau QUIT_TO_MENU.
 */
public class GameLoop implements Runnable {
    // Target durasi 1 frame = 50.000.000 nanodetik (50 ms) -> setara 20 tick/frame per detik (20 FPS)
    private static final long FRAME_NANOS = 50_000_000L;
    // Batas maksimum deltaTime (0,25 detik) agar pergerakan tidak "teleport" jika OS sempat lag/freeze
    private static final double MAX_DELTA = 0.25;

    private final GameWorld world;               // Referensi ke state dunia permainan (Model)
    private final CommandSource inputHandler;    // Abstraksi sumber input (DIP: bisa CLI atau SwingInputHandler)
    private final Renderer renderer;             // Abstraksi tampilan (DIP: bisa CLI atau GamePanel)

    // volatile menjamin perubahan nilai antar-thread (GUI EDT vs Thread GameLoop) langsung terbaca
    private volatile boolean running;
    private volatile Throwable failure;
    private double lastDeltaTime;                // Selisih waktu antar-frame terakhir (dalam detik)

    public GameLoop(GameWorld world, CommandSource inputHandler, Renderer renderer) {
        this.world = world;
        this.inputHandler = inputHandler;
        this.renderer = renderer;
    }

    @Override
    public void run() {
        running = true;
        try {
            long last = System.nanoTime(); // Catat waktu awal sebelum loop dimulai

            while (running) {
                long frameStart = System.nanoTime();
                // Hitung deltaTime (dalam detik) dan batasi maksimal sebesar MAX_DELTA
                lastDeltaTime = Math.min((frameStart - last) / 1_000_000_000.0, MAX_DELTA);
                last = frameStart;

                // 1. Proses semua input tombol yang masuk ke antrean sejak frame sebelumnya
                processInput();

                // 2. Majukan logika simulasi dunia HANYA jika status permainan sedang PLAYING
                if (world.getGameState() == GameState.PLAYING) {
                    tick(lastDeltaTime);
                }

                // 3. Gambar ulang layar pada setiap siklus (termasuk saat PAUSED/WIN/LOSE untuk overlay)
                if (running) {
                    renderer.render(world);
                }

                // 4. Hitung sisa waktu frame agar kecepatan loop stabil di ~20 FPS (tidak membebani CPU 100%)
                long sleepMs = (FRAME_NANOS - (System.nanoTime() - frameStart)) / 1_000_000L;
                if (running && sleepMs > 0) {
                    Thread.sleep(sleepMs); // Satu-satunya tempat sleep: pengatur laju loop
                }
            }
        } catch (InterruptedException e) {
            // Kembalikan status interrupt thread jika dihentikan paksa dari luar
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            // Simpan exception tak terduga agar GuiMain bisa menampilkannya lewat dialog error
            failure = e;
        } finally {
            running = false; // Pastikan flag selalu false saat loop keluar
        }
    }

    /** Menjalankan satu langkah simulasi logika permainan lalu mengecek kondisi akhir game. */
    public void tick(double deltaTime) {
        world.update(deltaTime);
        checkGameOver();
    }

    /** Mengubah status dari PLAYING ke PAUSED (menghentikan timer dan pergerakan). */
    public void pause() {
        if (world.getGameState() == GameState.PLAYING) {
            world.setGameState(GameState.PAUSED);
        }
    }

    /** Melanjutkan permainan dari status PAUSED kembali ke PLAYING. */
    public void resume() {
        if (world.getGameState() == GameState.PAUSED) {
            world.setGameState(GameState.PLAYING);
        }
    }

    /** Menghentikan loop secara aman (dipanggil saat window ditutup atau kembali ke menu). */
    public void stop() {
        running = false;
    }

    /** Mengembalikan error penyebab loop berhenti mendadak, atau null jika berhenti normal. */
    public Throwable getFailure() {
        return failure;
    }

    /** Menguras seluruh Command yang ada di antrean CommandSource pada frame ini. */
    private void processInput() {
        Command command;
        while ((command = inputHandler.poll()) != null) {
            handle(command);
        }
    }

    /** Memetakan setiap Command ke aksi yang sesuai berdasarkan GameState saat ini. */
    private void handle(Command command) {
        GameState state = world.getGameState();
        // Aksi RESTART dan QUIT_TO_MENU hanya boleh dijalankan saat jeda atau permainan selesai
        boolean ended = state == GameState.PAUSED || state == GameState.WIN || state == GameState.LOSE;

        switch (command) {
            // Perintah pergerakan 4 arah
            case MOVE_UP -> move(Direction.UP);
            case MOVE_DOWN -> move(Direction.DOWN);
            case MOVE_LEFT -> move(Direction.LEFT);
            case MOVE_RIGHT -> move(Direction.RIGHT);

            // Perintah terkait bom (hanya aktif saat PLAYING)
            case PLACE_BOMB, DETONATE, SELECT_NORMAL_BOMB, SELECT_PUMPED_BOMB, SELECT_REMOTE_BOMB -> {
                if (state == GameState.PLAYING) {
                    var player = world.getPlayer();

                    switch (command) {
                        case PLACE_BOMB -> player.placeBomb(world);
                        case DETONATE -> player.detonateRemoteBombs(world);
                        case SELECT_NORMAL_BOMB -> player.selectBomb(BombType.NORMAL);
                        case SELECT_PUMPED_BOMB -> player.selectBomb(BombType.PUMPED);
                        case SELECT_REMOTE_BOMB -> player.selectBomb(BombType.REMOTE);
                    }
                }
            }

            // Perintah kontrol siklus permainan
            case PAUSE -> pause();
            case RESUME -> resume();
            case RESTART -> {
                if (ended) {
                    world.restart(); // Bangun ulang seluruh state GameWorld dari awal
                }
            }
            case QUIT_TO_MENU -> {
                if (ended) {
                    world.setGameState(GameState.MENU);
                    running = false; // Hentikan loop agar thread selesai dan GuiMain kembali ke showMenu()
                }
            }
        }
    }

    /** Meneruskan perintah gerak pemain beserta deltaTime frame terakhir ke objek Player. */
    private void move(Direction direction) {
        if (world.getGameState() == GameState.PLAYING) {
            world.getPlayer().move(direction, lastDeltaTime, world);
        }
    }

    /** Mengevaluasi aturan menang dan kalah setelah world di-update pada tick ini. */
    private void checkGameOver() {
        if (world.getGameState() != GameState.PLAYING) {
            return;
        }
        // Kalah jika waktu habis (<= 0 detik) ATAU nyawa pemain habis (<= 0)
        if (world.getRemainingSeconds() <= 0 || world.getPlayer().getLives() <= 0) {
            world.onLose();
        // Menang jika seluruh Normal Enemy & Boss sudah kalah DAN pemain berdiri di tile Exit
        } else if (world.allBossesDefeated() && world.isPlayerOnExit()) {
            world.onWin();
        }
    }
}