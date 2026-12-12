package nangorblast.core;

/**
 * Kontrak interface untuk penyedia input pemain (abstraksi antara UI dan Core).
 *
 * Penerapan SOLID:
 * - Dependency Inversion Principle (DIP): GameLoop di paket core hanya bergantung
 *   pada interface ini, bukan pada kelas konkret UI seperti SwingInputHandler.
 *   Artinya sumber input bisa diganti (mis. dari CLI ke Swing GUI) tanpa mengubah GameLoop.
 * - Interface Segregation Principle (ISP): Interface dibuat ramping dengan satu method
 *   spesifik agar kelas implementasinya tidak terbebani method yang tidak relevan.
 */
public interface CommandSource {
    /**
     * Mengambil dan menghapus satu perintah berikutnya dari antrean input (non-blocking).
     * @return objek Command jika ada input yang menunggu, atau null jika antrean kosong.
     */
    Command poll();
}