package me.eigenraven.lwjgl3ify.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

final class ClassManifest extends Manifest {

    private Map<String, Attributes> sourceEntries;
    private Entries view;

    ClassManifest(Manifest template) {
        getMainAttributes().putAll(template.getMainAttributes());
        sourceEntries = template.getEntries();
    }

    @Override
    public synchronized Attributes getAttributes(String name) {
        Map<String, Attributes> entries = super.getEntries();
        Attributes local = entries.get(name);
        if (local == null && sourceEntries != null) {
            Attributes source = sourceEntries.get(name);
            if (source != null) {
                local = new Attributes(source);
                entries.put(name, local);
            }
        }
        return local;
    }

    @Override
    public synchronized Map<String, Attributes> getEntries() {
        if (view == null) {
            if (sourceEntries == null) return super.getEntries();
            view = new Entries();
        }
        return view;
    }

    private synchronized Map<String, Attributes> materializeEntries() {
        Map<String, Attributes> entries = super.getEntries();
        if (sourceEntries != null) {
            for (Map.Entry<String, Attributes> e : sourceEntries.entrySet()) {
                if (!entries.containsKey(e.getKey())) entries.put(e.getKey(), new Attributes(e.getValue()));
            }
            sourceEntries = null;
        }
        return entries;
    }

    @Override
    public void clear() {
        sourceEntries = null;
        super.clear();
    }

    @Override
    public void read(InputStream in) throws IOException {
        materializeEntries();
        super.read(in);
    }

    @Override
    public void write(OutputStream out) throws IOException {
        materializeEntries();
        super.write(out);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Manifest)) return false;
        Manifest other = (Manifest) o;
        return getMainAttributes().equals(other.getMainAttributes()) && getEntries().equals(other.getEntries());
    }

    @Override
    public int hashCode() {
        return getMainAttributes().hashCode() + getEntries().hashCode();
    }

    private final class Entries extends AbstractMap<String, Attributes> {

        private Set<Entry<String, Attributes>> entrySet;

        @Override
        public Attributes get(Object key) {
            return key == null || key instanceof String ? getAttributes((String) key) : null;
        }

        @Override
        public int size() {
            synchronized (ClassManifest.this) {
                return sourceEntries != null ? sourceEntries.size() : ClassManifest.super.getEntries().size();
            }
        }

        @Override
        public boolean containsKey(Object key) {
            synchronized (ClassManifest.this) {
                return (sourceEntries != null ? sourceEntries : ClassManifest.super.getEntries()).containsKey(key);
            }
        }

        @Override
        public Attributes put(String key, Attributes value) {
            return materializeEntries().put(key, value);
        }

        @Override
        public Attributes remove(Object key) {
            return containsKey(key) ? materializeEntries().remove(key) : null;
        }

        @Override
        public void clear() {
            sourceEntries = null;
            ClassManifest.super.getEntries().clear();
        }

        @Override
        public Set<Entry<String, Attributes>> entrySet() {
            if (entrySet == null) {
                if (sourceEntries == null) return ClassManifest.super.getEntries().entrySet();
                entrySet = new AbstractSet<Entry<String, Attributes>>() {
                    @Override
                    public Iterator<Entry<String, Attributes>> iterator() {
                        return materializeEntries().entrySet().iterator();
                    }

                    @Override
                    public int size() {
                        return Entries.this.size();
                    }

                    @Override
                    public boolean contains(Object candidate) {
                        if (!(candidate instanceof Entry)) return false;
                        Entry<?, ?> entry = (Entry<?, ?>) candidate;
                        Object key = entry.getKey();
                        Attributes local = Entries.this.get(key);
                        return local != null ? local.equals(entry.getValue())
                                : entry.getValue() == null && Entries.this.containsKey(key);
                    }

                    @Override
                    public void clear() {
                        Entries.this.clear();
                    }
                };
            }
            return entrySet;
        }
    }
}
