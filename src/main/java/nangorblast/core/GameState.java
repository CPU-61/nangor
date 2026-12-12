package nangorblast.core;

/**
 * Enum yang merepresentasikan kondisi/fase permainan saat ini (F09.2).
 * Digunakan sebagai state machine sederhana untuk mengatur alur loop dan tampilan UI.
 */
public enum GameState {
    MENU,     // Pemain berada di layar menu utama (game loop belum berjalan / sudah berhenti)
    PLAYING,  // Permainan aktif: timer berjalan, input gerak/bom diproses, entitas di-update
    PAUSED,   // Permainan dijeda: update logika & timer berhenti, tapi layar tetap di-render
    WIN,      // Kondisi menang terpenuhi (semua musuh + boss kalah & pemain masuk tile Exit)
    LOSE      // Kondisi kalah terpenuhi (nyawa habis atau waktu 300 detik mencapai 0)
}