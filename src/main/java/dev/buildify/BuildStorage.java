package dev.buildify;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Reads and writes builds as gzip files (own format, no WorldEdit needed). */
public final class BuildStorage {
    private static final int MAGIC = 0xB1D1F1A1;
    private static final int VERSION = 1;

    private final File dir;
    private final Logger log;
    private final Map<String, Build> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Build> eldest) {
            return size() > 8;
        }
    };

    public BuildStorage(File dir, Logger log) {
        this.dir = dir;
        this.log = log;
        dir.mkdirs();
    }

    public void save(String id, Build b) throws IOException {
        File tmp = new File(dir, id + ".bdy.tmp");
        File target = new File(dir, id + ".bdy");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(new FileOutputStream(tmp))))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(b.sx);
            out.writeInt(b.sy);
            out.writeInt(b.sz);
            out.writeInt(b.palette.length);
            for (String s : b.palette) out.writeUTF(s);
            for (int v : b.blocks) out.writeShort(v);
            out.writeInt(b.signs.size());
            for (Build.SignText st : b.signs) {
                out.writeInt(st.x());
                out.writeInt(st.y());
                out.writeInt(st.z());
                for (int i = 0; i < 4; i++) out.writeUTF(nz(st.front()[i]));
                for (int i = 0; i < 4; i++) out.writeUTF(nz(st.back()[i]));
            }
        }
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        synchronized (this) {
            cache.put(id, b);
        }
    }

    public synchronized Build load(String id) {
        Build cached = cache.get(id);
        if (cached != null) return cached;
        File f = new File(dir, id + ".bdy");
        if (!f.exists()) return null;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(new FileInputStream(f))))) {
            if (in.readInt() != MAGIC) throw new IOException("Not a Buildify file");
            if (in.readInt() != VERSION) throw new IOException("Unsupported version");
            int sx = in.readInt(), sy = in.readInt(), sz = in.readInt();
            int paletteSize = in.readInt();
            String[] palette = new String[paletteSize];
            for (int i = 0; i < paletteSize; i++) palette[i] = in.readUTF();
            int[] blocks = new int[sx * sy * sz];
            for (int i = 0; i < blocks.length; i++) blocks[i] = in.readUnsignedShort();
            int signCount = in.readInt();
            List<Build.SignText> signs = new ArrayList<>();
            for (int i = 0; i < signCount; i++) {
                int x = in.readInt(), y = in.readInt(), z = in.readInt();
                String[] front = new String[4];
                String[] back = new String[4];
                for (int k = 0; k < 4; k++) front[k] = in.readUTF();
                for (int k = 0; k < 4; k++) back[k] = in.readUTF();
                signs.add(new Build.SignText(x, y, z, front, back));
            }
            Build b = new Build(sx, sy, sz, palette, blocks, signs);
            cache.put(id, b);
            return b;
        } catch (IOException ex) {
            log.log(Level.WARNING, "Could not load build " + id, ex);
            return null;
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
