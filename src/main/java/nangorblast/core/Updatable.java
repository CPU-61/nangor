package nangorblast.core;

/**
 * Kontrak interface untuk seluruh objek/entitas yang state-nya berubah seiring berjalannya waktu
 * (seperti GameWorld, Map, Player, Enemy, Bomb, dan Explosion).
 *
 * Penerapan SOLID (Interface Segregation Principle / ISP):
 * - Dipisah dari interface GameEntity agar entitas statis seperti PowerUp tidak dipaksa
 *   mengimplementasikan method update() yang kosong.
 *
 * Aturan Sinkronisasi Waktu:
 * - Seluruh timer (fuse bom, durasi ledakan, invulnerability, cooldown boss) dihitung dari
 *   akumulasi `deltaTime` (dalam detik) agar simulasi konsisten dan tidak bergantung kecepatan CPU.
 */
public interface Updatable {
    /** Memperbarui state objek berdasarkan selisih waktu sejak frame sebelumnya (dalam detik). */
    void update(double deltaTime);
}