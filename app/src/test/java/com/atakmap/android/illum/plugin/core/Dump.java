package com.atakmap.android.illum.plugin.core;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.CRC32;

/**
 * Writes any core object as stable text for the golden files: instance
 * fields sorted by name, nested core objects and lists indented, times as
 * ISO UTC to the millisecond, doubles to 6 decimals, floats to 4, and long
 * arrays summarised as length, first, last and a CRC of the rounded values
 * (so the files stay readable and the same on every machine).
 */
final class Dump {

    private Dump() {
    }

    /** Longs at least this large are instants (UTC milliseconds). */
    static final long INSTANT_MIN = 100000000000L; // 1973

    static String of(Object o) {
        StringBuilder sb = new StringBuilder();
        obj(sb, "", o);
        return sb.toString();
    }

    static void obj(StringBuilder sb, String indent, Object o) {
        if (o == null) {
            sb.append(indent).append("null\n");
            return;
        }
        List<Field> fields = new ArrayList<>();
        for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields())
                if (!Modifier.isStatic(f.getModifiers()) && !f.isSynthetic())
                    fields.add(f);
        Collections.sort(fields, new Comparator<Field>() {
            @Override
            public int compare(Field a, Field b) {
                return a.getName().compareTo(b.getName());
            }
        });
        for (Field f : fields) {
            f.setAccessible(true);
            Object v;
            try {
                v = f.get(o);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
            field(sb, indent, f.getName(), v);
        }
    }

    static void field(StringBuilder sb, String indent, String name, Object v) {
        if (v instanceof List) {
            List<?> l = (List<?>) v;
            sb.append(indent).append(name).append(" [").append(l.size()).append("]\n");
            for (int i = 0; i < l.size(); i++) {
                Object e = l.get(i);
                if (isLeaf(e)) {
                    sb.append(indent).append("  [").append(i).append("] ")
                            .append(value(e)).append('\n');
                } else {
                    sb.append(indent).append("  [").append(i).append("]\n");
                    obj(sb, indent + "    ", e);
                }
            }
        } else if (isLeaf(v) || v.getClass().isArray()) {
            sb.append(indent).append(name).append('=').append(value(v)).append('\n');
        } else {
            sb.append(indent).append(name).append(":\n");
            obj(sb, indent + "  ", v);
        }
    }

    static boolean isLeaf(Object v) {
        return v == null || v instanceof Number || v instanceof Boolean
                || v instanceof String || v instanceof Enum || v instanceof Character
                || v.getClass().isArray();
    }

    static String value(Object v) {
        if (v == null)
            return "null";
        if (v instanceof Long)
            return time((Long) v);
        if (v instanceof Double)
            return Golden.num((Double) v, 6);
        if (v instanceof Float)
            return Golden.num((Float) v, 4);
        if (v instanceof String)
            return quote((String) v);
        if (v instanceof Enum)
            return ((Enum<?>) v).name();
        if (v instanceof float[])
            return floats((float[]) v);
        if (v instanceof double[])
            return doubles((double[]) v);
        if (v instanceof boolean[])
            return bools((boolean[]) v);
        if (v instanceof long[]) {
            long[] a = (long[]) v;
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < a.length; i++)
                sb.append(i > 0 ? "," : "").append(time(a[i]));
            return sb.append(']').toString();
        }
        return String.valueOf(v);
    }

    static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\n", "\\n") + "\"";
    }

    /** NONE, an ISO instant, or a plain number for small values. */
    static String time(long t) {
        if (t == NightReport.NONE)
            return "NONE";
        if (Math.abs(t) < INSTANT_MIN)
            return Long.toString(t);
        return iso(t);
    }

    static String iso(long t) {
        long day = CivilDate.floorDiv(t, 86400000L);
        long ms = t - day * 86400000L;
        int[] c = CivilDate.toCivil(day);
        return String.format(Locale.US, "%04d-%02d-%02dT%02d:%02d:%02d.%03dZ", c[0], c[1],
                c[2], ms / 3600000L, ms / 60000L % 60, ms / 1000L % 60, ms % 1000L);
    }

    static String floats(float[] a) {
        if (a.length == 0)
            return "len=0";
        StringBuilder all = new StringBuilder();
        for (float f : a)
            all.append(Golden.num(f, 4)).append(',');
        return "len=" + a.length + " first=" + Golden.num(a[0], 4) + " last="
                + Golden.num(a[a.length - 1], 4) + " crc=" + crc(all.toString());
    }

    static String doubles(double[] a) {
        if (a.length == 0)
            return "len=0";
        StringBuilder all = new StringBuilder();
        for (double d : a)
            all.append(Golden.num(d, 6)).append(',');
        return "len=" + a.length + " first=" + Golden.num(a[0], 6) + " last="
                + Golden.num(a[a.length - 1], 6) + " crc=" + crc(all.toString());
    }

    static String bools(boolean[] a) {
        StringBuilder all = new StringBuilder();
        int on = 0;
        for (boolean b : a) {
            all.append(b ? '1' : '0');
            if (b)
                on++;
        }
        return "len=" + a.length + " true=" + on + " crc=" + crc(all.toString());
    }

    static String crc(String s) {
        CRC32 c = new CRC32();
        c.update(s.getBytes(StandardCharsets.UTF_8));
        return String.format(Locale.US, "%08x", c.getValue());
    }
}
