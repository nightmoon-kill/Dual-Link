package com.nakpaaiyaa.duallink;

import android.content.ContentResolver;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class SaveStore {
    private static final int MAX_ROM = 32 * 1024 * 1024;
    private static final int MAX_SAVE = 2 * 1024 * 1024;
    private final File base;
    private final ContentResolver resolver;

    SaveStore(File base, ContentResolver resolver) {
        this.base = base;
        this.resolver = resolver;
    }

    File rom(String hash) { return new File(base, "rom-" + hash + ".bin"); }

    AtomicFile save(String hash, int side) {
        return new AtomicFile(new File(base, "save-" + hash + "-" + (side == 0 ? "A" : "B") + ".sav"));
    }

    String importRom(Uri uri) throws IOException {
        File temp = File.createTempFile("import-", ".rom", base);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = input(uri); OutputStream output = new FileOutputStream(temp)) {
                copy(input, output, MAX_ROM, digest);
            }
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) hash.append(Character.forDigit((b >>> 4) & 15, 16))
                                               .append(Character.forDigit(b & 15, 16));
            File target = rom(hash.toString());
            if (!target.isFile() && !temp.renameTo(target)) throw new IOException("ROM");
            return hash.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        } finally {
            temp.delete();
        }
    }

    void importSave(Uri uri, String hash, int side) throws IOException {
        // .sav and RetroArch mGBA .srm contain cartridge save data. Copy the
        // bytes as-is and keep the internal save path used by existing installs.
        AtomicFile save = save(hash, side);
        FileOutputStream output = save.startWrite();
        try (InputStream input = input(uri)) {
            copy(input, output, MAX_SAVE, null);
            save.finishWrite(output);
        } catch (IOException | RuntimeException e) {
            save.failWrite(output);
            throw e;
        }
    }

    void exportSave(Uri uri, String hash, int side) throws IOException {
        try (InputStream input = save(hash, side).openRead(); OutputStream output = resolver.openOutputStream(uri, "wt")) {
            if (output == null) throw new IOException("output");
            copy(input, output, MAX_SAVE, null);
        }
    }

    private InputStream input(Uri uri) throws IOException {
        InputStream input = resolver.openInputStream(uri);
        if (input == null) throw new IOException("input");
        return input;
    }

    private static void copy(InputStream input, OutputStream output, int limit, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[32768];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new IOException("file size");
            if (digest != null) digest.update(buffer, 0, count);
            output.write(buffer, 0, count);
        }
        if (total == 0) throw new IOException("empty file");
    }
}
