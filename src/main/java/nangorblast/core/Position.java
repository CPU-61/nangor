package nangorblast.core;

/**
 * Merepresentasikan koordinat tile pada grid peta (kolom x, baris y), dimulai dari indeks 0.
 *
 * Menggunakan Java `record`:
 * - Bersifat immutable (field x dan y final, tidak bisa diubah setelah dibuat).
 * - Otomatis menghasilkan method equals(), hashCode(), toString(), serta accessor x() dan y().
 * - Implementasi equals() dan hashCode() otomatis ini sangat penting agar Position bisa dipakai
 *   sebagai key di Map<Position, Block> maupun elemen di Set<Position> (mis. area ledakan).
 */
public record Position(int x, int y) {

    // Alias getter bergaya JavaBean untuk kompatibilitas dengan pemanggil yang memakai getX()/getY()
    public int getX() { return x; }
    public int getY() { return y; }

    /**
     * Menghasilkan objek Position baru yang bergeser 1 tile ke arah `direction`.
     * Tidak mengubah objek Position saat ini (mempertahankan sifat immutability).
     */
    public Position translate(Direction direction) {
        return new Position(x + direction.dx(), y + direction.dy());
    }
}