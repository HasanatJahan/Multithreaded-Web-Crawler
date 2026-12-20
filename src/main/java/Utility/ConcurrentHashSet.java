package Utility;
import java.util.Set;

// Java imports
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ConcurrentHashSet<E> {
    private final Set<E> set;

    public ConcurrentHashSet() {
        set = Collections.newSetFromMap(new ConcurrentHashMap<E, Boolean>());
    }

    public boolean add(E element) {
        return set.add(element);
    }

    public boolean remove(Object element) {
        if (set.contains(element)) {
            return set.remove(element);
        } else {
            return false;
        }
    }

    public boolean contains(Object element) {
        return set.contains(element);
    }

    public int size() {
        return set.size();
    }

    public void clear() {
        set.clear();
    }

    public boolean isEmpty() {
        return set.isEmpty();
    }

    // return underlying thread-safe data structure
    public Set<E> getSet() {
        return set;
    }
}
