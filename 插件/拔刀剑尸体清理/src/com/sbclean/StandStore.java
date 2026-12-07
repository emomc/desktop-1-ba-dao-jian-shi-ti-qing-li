package com.sbclean;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 尸体档案：记录每具尸体首次被发现的时间与分类，并持久化到 plugs/SlashBladeCleaner/stands.dat。
 * 用“首次出现时间”而不是 ticksLived 计算寿命，服务器重启 / 区块卸载后仍然连续。
 */
public final class StandStore {

    public static final class Record {
        public long firstSeen;
        public long lastSeen;
        public StandKind kind;

        public Record(long firstSeen, long lastSeen, StandKind kind) {
            this.firstSeen = firstSeen;
            this.lastSeen = lastSeen;
            this.kind = kind;
        }
    }

    private final File file;
    private final Map<String, Record> records = new LinkedHashMap<String, Record>();
    private boolean dirty;

    public StandStore(File file) {
        this.file = file;
    }

    public Record get(String key) {
        return records.get(key);
    }

    public Record register(String key, StandKind kind, long now) {
        Record r = new Record(now, now, kind);
        records.put(key, r);
        dirty = true;
        return r;
    }

    public void touch(Record r, long now) {
        r.lastSeen = now;
    }

    public void adopt(String key, long now) {
        Record r = records.get(key);
        if (r == null) {
            register(key, StandKind.DEATH_DROP, now);
        } else {
            r.kind = StandKind.DEATH_DROP;
            r.firstSeen = Math.min(r.firstSeen, now);
            r.lastSeen = now;
            dirty = true;
        }
    }

    public int size() {
        return records.size();
    }

    public int countKind(StandKind kind) {
        int n = 0;
        for (Record r : records.values()) {
            if (r.kind == kind) {
                n++;
            }
        }
        return n;
    }

    public List<String> keys() {
        return new ArrayList<String>(records.keySet());
    }

    /** 清理长期没再出现的记录（例如已被世界删除的尸体）。 */
    public void prune(long now, long maxIdleMillis) {
        Iterator<Map.Entry<String, Record>> it = records.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Record> e = it.next();
            if (now - e.getValue().lastSeen > maxIdleMillis) {
                it.remove();
                dirty = true;
            }
        }
    }

    public void save() {
        if (!dirty) {
            return;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return;
        }
        File tmp = new File(file.getAbsolutePath() + ".tmp");
        Writer w = null;
        try {
            w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            w.write("# uuid|firstSeenMillis|lastSeenMillis|kind\n");
            for (Map.Entry<String, Record> e : records.entrySet()) {
                Record r = e.getValue();
                w.write(e.getKey());
                w.write('|');
                w.write(Long.toString(r.firstSeen));
                w.write('|');
                w.write(Long.toString(r.lastSeen));
                w.write('|');
                w.write(r.kind.name());
                w.write('\n');
            }
            w.flush();
            w.close();
            w = null;
            if (file.exists() && !file.delete()) {
                return;
            }
            if (!tmp.renameTo(file)) {
                // 有些文件系统不允许覆盖式 rename，退化为复制
                copy(tmp, file);
                tmp.delete();
            }
            dirty = false;
        } catch (IOException ex) {
            // 保持 dirty，下次再试
        } finally {
            if (w != null) {
                try {
                    w.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void copy(File from, File to) throws IOException {
        byte[] buf = new byte[8192];
        java.io.FileInputStream in = new java.io.FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to);
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
            out.close();
        }
    }

    public void load() {
        records.clear();
        if (file == null || !file.isFile()) {
            return;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(file), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\|");
                if (parts.length < 4) {
                    continue;
                }
                try {
                    StandKind kind = StandKind.valueOf(parts[3]);
                    records.put(parts[0], new Record(Long.parseLong(parts[1]), Long.parseLong(parts[2]), kind));
                } catch (IllegalArgumentException ignored) {
                    // 损坏的行直接跳过
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
        dirty = false;
    }
}
