package nangorblast.core;

/**
 * Daftar seluruh perintah (input abstrak) yang dapat dikirim oleh pemain.
 * Penghasil (Producer): CommandSource (mis. SwingInputHandler saat tombol ditekan).
 * Konsumen (Consumer): GameLoop (dieksekusi di dalam method handle(Command)).
 */
public enum Command {
    // Perintah pergerakan karakter (Player) ke 4 arah mata angin
    MOVE_UP, MOVE_DOWN, MOVE_LEFT, MOVE_RIGHT,

    // Perintah aksi bom: meletakkan bom aktif di tile pemain & meledakkan Remote Bomb
    PLACE_BOMB, DETONATE,

    // Perintah mengganti jenis bom yang sedang dipilih pemain (tombol 1, 2, 3)
    SELECT_NORMAL_BOMB, SELECT_PUMPED_BOMB, SELECT_REMOTE_BOMB,

    // Perintah kontrol siklus & navigasi status permainan (GameState)
    PAUSE,        // Menjeda permainan saat status PLAYING
    RESUME,       // Melanjutkan permainan saat status PAUSED
    RESTART,      // Mengulang permainan dari awal (saat PAUSED, WIN, atau LOSE)
    QUIT_TO_MENU  // Keluar dari sesi permainan kembali ke menu utama
}