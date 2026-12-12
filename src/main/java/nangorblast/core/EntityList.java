package nangorblast.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Koleksi generik (Bounded Generics: <T extends GameEntity>) untuk mengelola entitas permainan.
 * Mengimplementasikan Iterable<T> sehingga objek EntityList dapat langsung di-loop dengan for-each.
 *
 * Keamanan Iterasi (Defensive Copy):
 * - Saat memproses ledakan berantai (chain reaction) atau memunculkan Power-Up baru di tengah
 *   siklus update, entitas baru ditambahkan ke `items` sementara loop masih berjalan.
 * - Dengan melakukan iterasi pada salinan daftar (`snapshot()`), program terhindar dari
 *   ConcurrentModificationException.
 */
public class EntityList<T extends GameEntity> implements Iterable<T> {
    // Daftar internal penyimpanan entitas aktif maupun yang baru dinonaktifkan
    private final List<T> items = new ArrayList<>();

    /** Menambahkan entitas baru (mis. Bomb, Explosion, Enemy, PowerUp) ke dalam daftar. */
    public void add(T entity) {
        items.add(entity);
    }

    /** Menghapus entitas tertentu secara eksplisit dari daftar. */
    public boolean remove(T entity) {
        return items.remove(entity);
    }

    /** Mengosongkan seluruh isi daftar (dipanggil saat GameWorld.initialize() / restart). */
    public void clear() {
        items.clear();
    }

    /** Mengembalikan jumlah total entitas yang tersimpan saat ini. */
    public int size() {
        return items.size();
    }

    /** Mengecek apakah daftar entitas kosong. */
    public boolean isEmpty() {
        return items.isEmpty();
    }

    /**
     * Membuat salinan dangkal (shallow copy) dari daftar entitas saat ini.
     * Aman dipakai untuk iterasi atau dibaca oleh Renderer sementara daftar aslinya berubah.
     */
    public List<T> snapshot() {
        return new ArrayList<>(items);
    }

    /**
     * Mencari semua entitas yang masih aktif (`isActive() == true`) pada koordinat `position`.
     * Dipakai GameWorld untuk mengecek tabrakan, penghalang gerak, dan keberadaan bom/musuh.
     */
    public List<T> findAt(Position position) {
        List<T> result = new ArrayList<>();
        for (T entity : items) {
            if (entity.isActive() && entity.getPosition().equals(position)) {
                result.add(entity);
            }
        }
        return result;
    }

    /**
     * Memperbarui seluruh entitas yang mengimplementasikan interface Updatable (Polymorphism).
     * Memakai snapshot() agar entitas baru yang muncul saat update tidak memicu error iterasi.
     */
    public void updateAll(double deltaTime) {
        for (T entity : snapshot()) {
            // Pattern matching instanceof: hanya panggil update() jika entitas memang Updatable
            if (entity instanceof Updatable updatable) {
                updatable.update(deltaTime);
            }
        }
    }

    /** Membersihkan seluruh entitas yang sudah mati atau selesai durasinya (`isActive() == false`). */
    public void removeInactive() {
        items.removeIf(entity -> !entity.isActive());
    }

    /** Menyediakan iterator berbasis snapshot() untuk mendukung sintaks enhanced for-loop. */
    @Override
    public Iterator<T> iterator() {
        return snapshot().iterator();
    }
}