package com.nakpaaiyaa.duallink;

import android.content.ContentResolver;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class SaveStore {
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

    static final class ImportedRom {
        final String hash;
        final String name;

        ImportedRom(String hash, String name) {
            this.hash = hash;
            this.name = name;
        }
    }

    static final class RomImportException extends IOException {
        final int message;

        RomImportException(int message) {
            this.message = message;
        }
    }

    private static final class FileTooLargeException extends IOException {}

    ImportedRom importRom(Uri uri, String displayName) throws IOException {
        File temp = File.createTempFile("import-", ".rom", base);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String name = displayName == null ? "" : displayName.trim();
            try (BufferedInputStream input = new BufferedInputStream(input(uri))) {
                byte[] header = new byte[RomFormat.HEADER_PREFIX];
                input.mark(header.length);
                int read = 0;
                while (read < header.length) {
                    int count = input.read(header, read, header.length - read);
                    if (count < 0) break;
                    read += count;
                }
                input.reset();
                boolean gameBoy = RomFormat.isGameBoyName(name);
                boolean validDs = read == header.length && RomFormat.hasDsHeader(header, Long.MAX_VALUE);
                boolean dsName = RomFormat.isDsName(name);
                if (dsName && !validDs) throw new RomImportException(R.string.invalid_ds_rom);
                if (!gameBoy && !validDs) throw new RomImportException(R.string.unsupported_rom_file);
                boolean nds = !gameBoy;
                int limit = nds ? RomFormat.MAX_DS_ROM : RomFormat.MAX_GB_ROM;
                try (OutputStream output = new FileOutputStream(temp)) {
                    int length = copy(input, output, limit, digest);
                    if (nds && !RomFormat.hasDsHeader(header, length)) {
                        throw new RomImportException(R.string.invalid_ds_rom);
                    }
                } catch (FileTooLargeException e) {
                    throw new RomImportException(nds ? R.string.ds_rom_too_large : R.string.gb_rom_too_large);
                }
                if (nds && !dsName) name = (name.isEmpty() ? "Nintendo DS" : name) + ".nds";
            }
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) hash.append(Character.forDigit((b >>> 4) & 15, 16))
                                               .append(Character.forDigit(b & 15, 16));
            File target = rom(hash.toString());
            if (!target.isFile() && !temp.renameTo(target)) throw new IOException("ROM");
            return new ImportedRom(hash.toString(), name);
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

    private static int copy(InputStream input, OutputStream output, int limit, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[32768];
        int total = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > limit) throw new FileTooLargeException();
            if (digest != null) digest.update(buffer, 0, count);
            output.write(buffer, 0, count);
        }
        if (total == 0) throw new IOException("empty file");
        return total;
    }
}
