package com.nakpaaiyaa.duallink;

import java.util.Locale;

final class RomFormat {
    static final int HEADER_PREFIX = 0x40;
    static final int MAX_GB_ROM = 32 * 1024 * 1024;
    static final int MAX_DS_ROM = 1024 * 1024 * 1024;

    static boolean isDsName(String name) {
        return name != null && name.trim().toLowerCase(Locale.ROOT).endsWith(".nds");
    }

    static boolean isGameBoyName(String name) {
        if (name == null) return false;
        String lower = name.trim().toLowerCase(Locale.ROOT);
        return lower.endsWith(".gb") || lower.endsWith(".gbc") || lower.endsWith(".gba");
    }

    static boolean hasDsHeader(byte[] header, long fileSize) {
        if (header.length < HEADER_PREFIX || fileSize < 0x1000) return false;
        long arm9Offset = word(header, 0x20);
        long arm9Size = word(header, 0x2c);
        long arm7Offset = word(header, 0x30);
        long arm7Size = word(header, 0x3c);
        if (arm9Offset >= 0x4000 && arm9Offset < 0x8000) arm9Size = Math.max(arm9Size, 0x800);
        return fits(arm9Offset, arm9Size, fileSize) && fits(arm7Offset, arm7Size, fileSize);
    }

    private static long word(byte[] header, int offset) {
        return (header[offset] & 0xffL) | ((header[offset + 1] & 0xffL) << 8)
                | ((header[offset + 2] & 0xffL) << 16) | ((header[offset + 3] & 0xffL) << 24);
    }

    private static boolean fits(long offset, long size, long fileSize) {
        return offset >= 0x200 && offset % 4 == 0 && size > 0
                && offset + ((size + 3) & ~3L) <= fileSize;
    }
}
