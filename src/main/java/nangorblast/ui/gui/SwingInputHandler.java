package nangorblast.ui.gui;

import nangorblast.core.Command;
import nangorblast.core.CommandSource;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Implementasi CommandSource untuk Java Swing GUI.
 * Mewarisi KeyAdapter agar cukup meng-override keyPressed() dan keyReleased() saja.
 *
 * Concurrency (Lintas-Thread):
 * - keyPressed() & keyReleased() dipanggil oleh Swing Event Dispatch Thread (EDT).
 * - poll() dipanggil oleh background thread GameLoop.
 * - Menggunakan ConcurrentLinkedQueue dan keyword `volatile` agar aman tanpa race condition.
 */
public class SwingInputHandler extends KeyAdapter implements CommandSource {
    // Jeda tahan tombol sebelum gerakan berulang aktif (mencegah 1x tap cepat lompat 2 tile)
    private static final long HOLD_DELAY_MS = 220L;

    // Antrean thread-safe untuk aksi sekali tekan (bom, pause, ganti senjata, langkah awal)
    private final Queue<Command> oneShotQueue = new ConcurrentLinkedQueue<>();

    // Variabel volatile agar perubahan status tombol ditahan langsung terbaca oleh thread GameLoop
    private volatile Command heldMove = null;
    private volatile long heldSinceMs = 0L;

    // Penanda agar tombol yang ditahan hanya menghasilkan maksimal 1 perintah gerak per tick
    private boolean moveEmittedThisTick = false;

    /** Dipanggil otomatis oleh Swing saat pengguna menekan tombol keyboard. */
    @Override
    public void keyPressed(KeyEvent e) {
        Command moveCmd = toMoveCommand(e.getKeyCode());
        if (moveCmd != null) {
            // Saring auto-repeat bawaan OS: hanya proses jika tombol arah baru ditekan
            if (heldMove != moveCmd) {
                heldMove = moveCmd;
                heldSinceMs = System.currentTimeMillis();
                oneShotQueue.offer(moveCmd); // Langsung masukkan langkah pertama agar responsif
            }
            return;
        }

        // Petakan tombol aksi non-gerak ke enum Command dan masukkan ke antrean
        switch (e.getKeyCode()) {
            case KeyEvent.VK_SPACE -> oneShotQueue.offer(Command.PLACE_BOMB);
            case KeyEvent.VK_E     -> oneShotQueue.offer(Command.DETONATE);
            case KeyEvent.VK_1     -> oneShotQueue.offer(Command.SELECT_NORMAL_BOMB);
            case KeyEvent.VK_2     -> oneShotQueue.offer(Command.SELECT_PUMPED_BOMB);
            case KeyEvent.VK_3     -> oneShotQueue.offer(Command.SELECT_REMOTE_BOMB);
            case KeyEvent.VK_P     -> oneShotQueue.offer(Command.PAUSE);
            case KeyEvent.VK_C     -> oneShotQueue.offer(Command.RESUME);
            case KeyEvent.VK_R     -> oneShotQueue.offer(Command.RESTART);
            case KeyEvent.VK_Q     -> oneShotQueue.offer(Command.QUIT_TO_MENU);
            default -> { }
        }
    }

    /** Dipanggil otomatis oleh Swing saat pengguna melepas tombol keyboard. */
    @Override
    public void keyReleased(KeyEvent e) {
        Command released = toMoveCommand(e.getKeyCode());
        // Hentikan status tahan hanya jika tombol yang dilepas sama dengan arah yang sedang ditahan
        if (released != null && released == heldMove) {
            heldMove = null;
        }
    }

    /**
     * Diambil oleh GameLoop dalam loop `while ((cmd = inputHandler.poll()) != null)` tiap tick.
     */
    @Override
    public Command poll() {
        // 1. Prioritaskan mengambil aksi dari antrean oneShotQueue terlebih dahulu
        Command next = oneShotQueue.poll();
        if (next != null) {
            if (isMoveCommand(next)) {
                moveEmittedThisTick = true;
            }
            return next;
        }

        // 2. Jika antrean kosong, cek apakah tombol arah masih ditahan melewati HOLD_DELAY_MS
        if (!moveEmittedThisTick
                && heldMove != null
                && System.currentTimeMillis() - heldSinceMs >= HOLD_DELAY_MS) {
            moveEmittedThisTick = true; // Tandai sudah emitir gerak di tick ini agar loop while berhenti
            return heldMove;
        }

        // 3. Reset flag pada panggilan akhir tick sebelum mengembalikan null
        moveEmittedThisTick = false;
        return null;
    }

    /** Mengonversi kode tombol WASD atau Panah menjadi Command arah gerak. */
    private Command toMoveCommand(int keyCode) {
        return switch (keyCode) {
            case KeyEvent.VK_W, KeyEvent.VK_UP    -> Command.MOVE_UP;
            case KeyEvent.VK_S, KeyEvent.VK_DOWN  -> Command.MOVE_DOWN;
            case KeyEvent.VK_A, KeyEvent.VK_LEFT  -> Command.MOVE_LEFT;
            case KeyEvent.VK_D, KeyEvent.VK_RIGHT -> Command.MOVE_RIGHT;
            default -> null;
        };
    }

    /** Mengecek apakah suatu Command termasuk perintah pergerakan. */
    private boolean isMoveCommand(Command cmd) {
        return cmd == Command.MOVE_UP
                || cmd == Command.MOVE_DOWN
                || cmd == Command.MOVE_LEFT
                || cmd == Command.MOVE_RIGHT;
    }
}