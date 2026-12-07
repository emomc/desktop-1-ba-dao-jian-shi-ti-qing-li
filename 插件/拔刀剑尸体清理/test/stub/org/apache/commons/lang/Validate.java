package org.apache.commons.lang;

import java.util.Collection;
import java.util.Map;

/** 仅用于离线单测的极简 commons-lang 2.6 Validate 替身（服务器上用的是真正的 commons-lang-2.6.jar）。 */
public final class Validate {
    private Validate() {
    }

    public static void notNull(Object o) {
        if (o == null) throw new IllegalArgumentException("null");
    }

    public static void notNull(Object o, String m) {
        if (o == null) throw new IllegalArgumentException(m);
    }

    public static void notEmpty(String s) {
        if (s == null || s.isEmpty()) throw new IllegalArgumentException("empty");
    }

    public static void notEmpty(String s, String m) {
        if (s == null || s.isEmpty()) throw new IllegalArgumentException(m);
    }

    public static void notEmpty(Object[] a) {
        if (a == null || a.length == 0) throw new IllegalArgumentException("empty");
    }

    public static void notEmpty(Object[] a, String m) {
        if (a == null || a.length == 0) throw new IllegalArgumentException(m);
    }

    public static void notEmpty(Collection<?> c) {
        if (c == null || c.isEmpty()) throw new IllegalArgumentException("empty");
    }

    public static void notEmpty(Collection<?> c, String m) {
        if (c == null || c.isEmpty()) throw new IllegalArgumentException(m);
    }

    public static void notEmpty(Map<?, ?> m0) {
        if (m0 == null || m0.isEmpty()) throw new IllegalArgumentException("empty");
    }

    public static void notEmpty(Map<?, ?> m0, String m) {
        if (m0 == null || m0.isEmpty()) throw new IllegalArgumentException(m);
    }

    public static void isTrue(boolean b) {
        if (!b) throw new IllegalArgumentException("false");
    }

    public static void isTrue(boolean b, String m) {
        if (!b) throw new IllegalArgumentException(m);
    }

    public static void noNullElements(Object[] a) {
        if (a == null) throw new IllegalArgumentException("null");
        for (Object o : a) if (o == null) throw new IllegalArgumentException("null element");
    }

    public static void noNullElements(Object[] a, String m) {
        if (a == null) throw new IllegalArgumentException(m);
        for (Object o : a) if (o == null) throw new IllegalArgumentException(m);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void inclusiveBetween(Comparable a, Comparable b, Comparable c) {
        if (c.compareTo(a) < 0 || c.compareTo(b) > 0) throw new IllegalArgumentException("out of range");
    }
}
