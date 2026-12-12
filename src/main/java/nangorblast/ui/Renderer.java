package nangorblast.ui;

import nangorblast.core.GameWorld;

/**
 * Kontrak interface untuk komponen rendering tampilan permainan (View).
 *
 * Penerapan SOLID & Arsitektur:
 * - Dependency Inversion Principle (DIP): GameLoop di paket core bergantung pada abstraksi
 *   Renderer ini, bukan pada kelas konkret Swing (GamePanel). Tampilan bisa diganti dari
 *   CLI ke GUI tanpa menyentuh kode di paket core.
 * - Interface Segregation Principle (ISP): Hanya memiliki satu method spesifik render().
 * - Aturan MVC: Implementasi View hanya boleh MEMBACA state dari GameWorld, dilarang
 *   memodifikasi posisi, skor, atau entitas di dalamnya.
 */
public interface Renderer {
    /** Menggambar ulang seluruh state terkini dari GameWorld ke layar. */
    void render(GameWorld world);
}