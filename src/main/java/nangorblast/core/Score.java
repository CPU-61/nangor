package nangorblast.core;

/**
 * Pengelola skor pemain (F08).
 * Menerapkan Single Responsibility Principle (SRP): kelas ini hanya bertanggung jawab
 * menyimpan nilai skor dan menghitung rumus bonus kemenangan.
 */
public class Score {
    // Konstanta pengali bonus saat pemain berhasil memenangkan permainan
    private static final int POINTS_PER_LIFE = 100;   // +100 poin untuk setiap sisa nyawa
    private static final int POINTS_PER_SECOND = 10;  // +10 poin untuk setiap sisa detik waktu

    // Nilai skor saat ini (selalu dimulai dari 0)
    private int value = 0;

    /**
     * Menambahkan poin ke skor saat pemain mengalahkan Normal Enemy (100) atau Boss (scoreValue).
     * Catatan: komentar TODO di kode asli adalah sisa catatan awal integrasi;
     * pemanggilan saat ini sudah aman dilakukan oleh GameWorld lewat enemy.getScoreValue().
     */
    public void addPoints(int points) {
        value += points;
    }

    /**
     * Menghitung dan menambahkan bonus akhir permainan.
     * Hanya dipanggil oleh GameWorld.onWin() saat status berubah menjadi WIN (tidak dipanggil saat LOSE).
     * Rumus: nilai_sekarang + (sisa_nyawa * 100) + (sisa_detik * 10).
     */
    public void applyWinBonus(int lives, int remainingSeconds) {
        value += lives * POINTS_PER_LIFE + remainingSeconds * POINTS_PER_SECOND;
    }

    /** Mengembalikan skor ke 0 saat permainan di-restart. */
    public void reset() { value = 0; }

    /** Mengambil total skor terkini (dibaca oleh GamePanel untuk ditampilkan di HUD & layar WIN). */
    public int getValue() { return value; }
}