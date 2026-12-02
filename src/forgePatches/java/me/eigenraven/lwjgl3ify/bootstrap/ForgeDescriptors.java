package me.eigenraven.lwjgl3ify.bootstrap;

import java.util.Map;

public final class ForgeDescriptors {

    private ForgeDescriptors() {}

    public static Map<String, String> validate(Map<String, String> names) {
        for (Map.Entry<String, String> entry : names.entrySet()) {
            String name = entry.getKey();
            if (name.indexOf('/') >= 0 && !name.equals(entry.getValue())) return null;
        }
        return names;
    }

    public static boolean unchangedType(String name) {
        if (name == null || name.isEmpty()) return false;
        return name.charAt(0) == '[' ? typeEnd(name, 0, false) == name.length()
            : packagedNameEnd(name, 0) == name.length();
    }

    public static boolean unchangedDescriptor(String descriptor) {
        return descriptor != null && typeEnd(descriptor, 0, true) == descriptor.length();
    }

    public static boolean unchangedMethodDescriptor(String descriptor) {
        if (descriptor == null || !descriptor.startsWith("(")) return false;
        int slots = 0;
        int i = 1;
        while (i < descriptor.length()) {
            char type = descriptor.charAt(i);
            if (type == ')') return typeEnd(descriptor, i + 1, true) == descriptor.length();
            slots += type == 'J' || type == 'D' ? 2 : 1;
            i = typeEnd(descriptor, i, false);
            if (slots > 255 || i < 0) return false;
        }
        return false;
    }

    private static int typeEnd(String descriptor, int start, boolean allowVoid) {
        int i = start;
        while (i < descriptor.length() && descriptor.charAt(i) == '[') i++;
        if (i == descriptor.length() || i - start > 255) return -1;
        switch (descriptor.charAt(i)) {
            case 'B': case 'C': case 'D': case 'F': case 'I': case 'J': case 'S': case 'Z':
                return i + 1;
            case 'V':
                return allowVoid && i == start ? i + 1 : -1;
            case 'L':
                int end = packagedNameEnd(descriptor, i + 1);
                return end >= 0 && end < descriptor.length() ? end + 1 : -1;
            default:
                return -1;
        }
    }

    private static int packagedNameEnd(String text, int start) {
        boolean packaged = false;
        int segment = start;
        int i = start;
        for (; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ';') break;
            if (c == '/') {
                if (segment == i) return -1;
                segment = i + 1;
                packaged = true;
            } else if ((c == '$' && !packaged) || c == '.' || c == '[' || c == '<' || c == '>') {
                return -1;
            }
        }
        return packaged && i > segment ? i : -1;
    }
}
