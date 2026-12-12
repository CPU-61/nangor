package nangorblast.ui.gui;

import nangorblast.core.Direction;
import nangorblast.core.Position;

import java.awt.image.BufferedImage;

/**
 * Mengatur transisi frame sprite karakter Player (diam, langkah kaki kiri, langkah kaki kanan)
 * berdasarkan perubahan posisi tile dan arah hadap pemain.
 */
public class PlayerAnimator {
    // Durasi tampilan pose melangkah (180 ms) setelah pemain berpindah 1 tile
    private static final long STEP_DURATION_MS = 180L;

    private Position lastPos;                  // Koordinat tile pemain pada frame render sebelumnya
    private Direction facing = Direction.DOWN; // Arah hadap terakhir pemain (default menghadap bawah)
    private boolean useLeftFoot = true;        // Penanda pergantian kaki kiri/kanan tiap langkah
    private long stepUntilMs = 0L;             // Timestamp batas waktu animasi melangkah berakhir

    /**
     * Menentukan sprite Player yang tepat untuk digambar pada frame saat ini.
     * @param currentPos posisi tile pemain sekarang
     * @param modelDir   arah hadap dari objek Player di model
     * @param assets     penyedia cache gambar sprite dari AssetManager
     */
    public BufferedImage resolve(Position currentPos, Direction modelDir, AssetManager assets) {
        long now = System.currentTimeMillis();

        // 1. Tentukan arah hadap: prioritaskan arah dari model, atau tebak dari selisih posisi
        if (modelDir != null) {
            facing = modelDir;
        } else if (lastPos != null && !lastPos.equals(currentPos)) {
            facing = inferDirection(lastPos, currentPos);
        }

        // 2. Jika pemain baru saja berpindah tile, ganti kaki tumpuan & mulai timer animasi langkah
        if (lastPos != null && !lastPos.equals(currentPos)) {
            useLeftFoot = !useLeftFoot;
            stepUntilMs = now + STEP_DURATION_MS;
        }
        lastPos = currentPos;

        // 3. Pilih frame sprite: 0 = berdiri diam, 1 = langkah kiri, 2 = langkah kanan
        int frame = (now < stepUntilMs) ? (useLeftFoot ? 1 : 2) : 0;
        return assets.getPlayerSprite(facing, frame);
    }

    /** Mengembalikan state animasi ke kondisi awal (mis. saat restart atau respawn). */
    public void reset() {
        lastPos = null;
        facing = Direction.DOWN;
        stepUntilMs = 0L;
    }

    /** Menghitung arah gerak berdasarkan selisih koordinat posisi lama ke posisi baru. */
    private Direction inferDirection(Position from, Position to) {
        int dx = to.x() - from.x();
        int dy = to.y() - from.y();
        if (dx < 0) return Direction.LEFT;
        if (dx > 0) return Direction.RIGHT;
        if (dy < 0) return Direction.UP;
        return Direction.DOWN;
    }
}