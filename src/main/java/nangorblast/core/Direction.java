package nangorblast.core;

/**
 * Enum arah pergerakan pada grid 2D.
 * Sistem koordinat dimulai dari (0, 0) di pojok kiri atas:
 * - Sumbu X bertambah ke kanan (kolom).
 * - Sumbu Y bertambah ke bawah (baris), sehingga arah UP bernilai dy = -1.
 */
public enum Direction {
    UP(0, -1),     // Geser 0 kolom, naik 1 baris
    RIGHT(1, 0),   // Geser kanan 1 kolom, 0 baris
    DOWN(0, 1),    // Geser 0 kolom, turun 1 baris
    LEFT(-1, 0);   // Geser kiri 1 kolom, 0 baris

    // Enkapsulasi offset koordinat agar bersifat immutable (tidak bisa diubah)
    private final int dx;
    private final int dy;

    /** Konstruktor enum (otomatis bersifat private) untuk mengikat nilai dx dan dy tiap arah. */
    Direction(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /** Mengembalikan perubahan koordinat horizontal (-1, 0, atau +1). */
    public int dx() { return dx; }

    /** Mengembalikan perubahan koordinat vertikal (-1, 0, atau +1). */
    public int dy() { return dy; }
}