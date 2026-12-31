package com.unique.select.notes;

import android.content.Context;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Multi-format archive exporter supporting standard ZIP, WinZip AES-256 / ZipCrypto encrypted ZIP,
 * and 7z archives with configurable compression method, level, solid block size, and volume splitting.
 */
final class ArchiveExporter {
    static final class ExportEntry {
        final String archivePath;
        final byte[] inlineBytes;
        final File encryptedFile;
        ExportEntry(String archivePath, byte[] inlineBytes) {
            this.archivePath = archivePath;
            this.inlineBytes = inlineBytes;
            this.encryptedFile = null;
        }
        ExportEntry(String archivePath, File encryptedFile) {
            this.archivePath = archivePath;
            this.inlineBytes = null;
            this.encryptedFile = encryptedFile;
        }
    }

    static final class ExportOptions {
        String format = "zip";          // "zip" | "7z"
        String method = "deflate";      // zip: "deflate"|"store"; 7z: "deflate"|"bzip2"|"copy"
        int level = 6;                  // 0..9
        String blockSize = "4mb";       // "non-solid"|"1mb"|"4mb"|"16mb"|"64mb"|"solid"
        int splitMb = 0;                // 0 (single) | 1 | 5 | 10 | 25 | 100
        String encryption = "none";     // "none"|"aes256"|"zipcrypto"
        char[] password = new char[0];
        boolean includeNotesTxt = true;
        boolean includeNotesHtml = true;
        boolean includeBackupJson = true;
        String fileBaseName = "Notes-Export";
    }

    static final class ExportResult {
        final List<File> files;
        final String mimeType;
        ExportResult(List<File> files, String mimeType) {
            this.files = files;
            this.mimeType = mimeType;
        }
    }

    private ArchiveExporter() { }

    static ExportOptions parseOptions(JSONObject obj) {
        ExportOptions opt = new ExportOptions();
        if (obj == null) return opt;
        opt.format = optStr(obj, "format", "zip").toLowerCase(Locale.US);
        opt.method = optStr(obj, "method", "deflate").toLowerCase(Locale.US);
        opt.level = Math.max(0, Math.min(9, obj.optInt("level", 6)));
        opt.blockSize = optStr(obj, "blockSize", "4mb").toLowerCase(Locale.US);
        opt.splitMb = Math.max(0, obj.optInt("splitMb", 0));
        opt.encryption = optStr(obj, "encryption", "none").toLowerCase(Locale.US);
        String pw = obj.optString("password", "");
        if (!pw.isEmpty()) {
            opt.password = pw.toCharArray();
            if ("none".equals(opt.encryption)) opt.encryption = "aes256";
            if ("7z".equals(opt.format)) opt.format = "zip";
        }
        opt.includeNotesTxt = obj.optBoolean("includeNotesTxt", true);
        opt.includeNotesHtml = obj.optBoolean("includeNotesHtml", true);
        opt.includeBackupJson = obj.optBoolean("includeBackupJson", true);
        String base = sanitizeName(obj.optString("fileName", "Notes-Export"));
        if (!base.isEmpty()) opt.fileBaseName = base;
        return opt;
    }

    static ExportResult exportPayload(Context context, JSONObject payload, ExportOptions opt, File outDir) throws Exception {
        outDir.mkdirs();
        List<ExportEntry> entries = buildEntries(context, payload, opt);
        if (entries.isEmpty()) throw new IllegalArgumentException("Select at least one note, folder, or file to export.");

        String ext = "7z".equals(opt.format) ? ".7z" : ".zip";
        File primary = new File(outDir, opt.fileBaseName + ext);
        if (primary.exists()) primary.delete();

        try {
            if ("7z".equals(opt.format)) {
                write7z(context, entries, opt, primary);
            } else if (!"none".equals(opt.encryption) && opt.password.length > 0) {
                writeEncryptedZip(context, entries, opt, primary);
            } else {
                writeStandardZip(context, entries, opt, primary);
            }
        } finally {
            Arrays.fill(opt.password, '\0');
        }

        if (opt.splitMb > 0) {
            long partBytes = (long) opt.splitMb * 1024L * 1024L;
            if (primary.length() > partBytes) {
                List<File> parts = splitFile(primary, partBytes);
                primary.delete();
                return new ExportResult(parts, "application/octet-stream");
            }
        }
        String mime = "7z".equals(opt.format) ? "application/x-7z-compressed" : "application/zip";
        return new ExportResult(Collections.singletonList(primary), mime);
    }

    private static List<ExportEntry> buildEntries(Context context, JSONObject payload, ExportOptions opt) throws Exception {
        List<ExportEntry> entries = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();

        JSONArray folders = payload.optJSONArray("folders");
        if (folders == null) folders = new JSONArray();
        JSONArray notes = payload.optJSONArray("notes");
        if (notes == null) notes = new JSONArray();
        JSONArray looseFiles = payload.optJSONArray("files");
        if (looseFiles == null) looseFiles = new JSONArray();

        JSONObject backupCopy = payload.has("backup") ? new JSONObject(payload.getJSONObject("backup").toString()) : null;
        JSONObject backupState = backupCopy != null ? backupCopy.optJSONObject("state") : null;
        java.util.Map<String, String> pathToArchive = new java.util.HashMap<>();

        // Build folder id -> folder dir map
        java.util.Map<String, String> folderDirs = new java.util.HashMap<>();
        for (int i = 0; i < folders.length(); i++) {
            JSONObject folder = folders.getJSONObject(i);
            String fid = folder.optString("id", "");
            String rawName = sanitizeName(folder.optString("name", "Untitled folder"));
            if (rawName.isEmpty()) rawName = "Untitled folder";
            String prefix = folder.optBoolean("isPrivate", false) ? "Private/" : "";
            String dirName = uniquePath(usedNames, prefix + rawName + "/").replaceAll("/$", "");
            folderDirs.put(fid, dirName);

            JSONObject cover = folder.optJSONObject("cover");
            if (cover != null && !cover.optString("path", "").isEmpty()) {
                File f = safeFile(context, cover.optString("path"));
                if (f != null) {
                    String cname = sanitizeName(cover.optString("name", "cover.jpg"));
                    String ap = uniquePath(usedNames, dirName + "/_cover_" + cname);
                    entries.add(new ExportEntry(ap, f));
                    pathToArchive.put(cover.optString("path"), ap);
                }
            }
            JSONArray atts = folder.optJSONArray("attachments");
            if (atts != null) {
                for (int j = 0; j < atts.length(); j++) {
                    JSONObject att = atts.getJSONObject(j);
                    File f = safeFile(context, att.optString("path", ""));
                    if (f != null) {
                        String aname = sanitizeName(att.optString("name", "file"));
                        String ap = uniquePath(usedNames, dirName + "/files/" + aname);
                        entries.add(new ExportEntry(ap, f));
                        pathToArchive.put(att.optString("path"), ap);
                    }
                }
            }
        }

        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.getJSONObject(i);
            String fid = note.optString("folderId", "");
            String baseDir = folderDirs.get(fid);
            if (baseDir == null) {
                baseDir = note.optBoolean("isPrivate", false) ? "Private/Notes" : "Notes";
            }
            String title = sanitizeName(note.optString("title", ""));
            if (title.isEmpty()) title = "Untitled note";

            if (opt.includeNotesTxt) {
                String txtBody = note.optString("plainText", "");
                String fullTxt = title + "\n" + repeat('-', Math.min(40, title.length())) + "\n\n" + txtBody + "\n";
                entries.add(new ExportEntry(uniquePath(usedNames, baseDir + "/" + title + ".txt"),
                        fullTxt.getBytes(StandardCharsets.UTF_8)));
            }
            if (opt.includeNotesHtml) {
                String html = "<!doctype html><html><head><meta charset=\"utf-8\"><title>"
                        + esc(title) + "</title></head><body><h1>" + esc(title) + "</h1>"
                        + note.optString("content", "") + "</body></html>";
                entries.add(new ExportEntry(uniquePath(usedNames, baseDir + "/" + title + ".html"),
                        html.getBytes(StandardCharsets.UTF_8)));
            }
            JSONObject feat = note.optJSONObject("featureImage");
            if (feat != null && !feat.optString("path", "").isEmpty()) {
                File f = safeFile(context, feat.optString("path"));
                if (f != null) {
                    String fn = sanitizeName(feat.optString("name", "feature.jpg"));
                    String ap = uniquePath(usedNames, baseDir + "/attachments/_feature_" + fn);
                    entries.add(new ExportEntry(ap, f));
                    pathToArchive.put(feat.optString("path"), ap);
                }
            }
            JSONArray assets = note.optJSONArray("assets");
            if (assets != null) {
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject asset = assets.getJSONObject(j);
                    File f = safeFile(context, asset.optString("path", ""));
                    if (f != null) {
                        String aname = sanitizeName(asset.optString("name", "attachment"));
                        String ap = uniquePath(usedNames, baseDir + "/attachments/" + aname);
                        entries.add(new ExportEntry(ap, f));
                        pathToArchive.put(asset.optString("path"), ap);
                    }
                }
            }
        }

        for (int i = 0; i < looseFiles.length(); i++) {
            JSONObject lf = looseFiles.getJSONObject(i);
            File f = safeFile(context, lf.optString("path", ""));
            if (f != null) {
                String folderName = sanitizeName(lf.optString("folderName", "Files"));
                if (folderName.isEmpty()) folderName = "Files";
                String prefix = lf.optBoolean("isPrivate", false) ? "Private/" : "";
                String aname = sanitizeName(lf.optString("name", "file"));
                String ap = uniquePath(usedNames, prefix + folderName + "/" + aname);
                entries.add(new ExportEntry(ap, f));
                pathToArchive.put(lf.optString("path"), ap);
            }
        }

        if (opt.includeBackupJson && backupCopy != null) {
            if (backupState != null) {
                annotateArchivePaths(backupState.optJSONArray("folders"), pathToArchive, true);
                annotateArchivePaths(backupState.optJSONArray("notes"), pathToArchive, false);
            }
            byte[] jsonBytes = backupCopy.toString(2).getBytes(StandardCharsets.UTF_8);
            entries.add(new ExportEntry(uniquePath(usedNames, "notes-export.json"), jsonBytes));
        }

        return entries;
    }

    private static void writeStandardZip(Context context, List<ExportEntry> entries, ExportOptions opt, File dest) throws Exception {
        int bufSize = blockBufferSize(opt.blockSize);
        boolean store = "store".equals(opt.method) || opt.level == 0;
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(dest), bufSize))) {
            zos.setLevel(store ? Deflater.NO_COMPRESSION : opt.level);
            zos.setMethod(store ? ZipOutputStream.STORED : ZipOutputStream.DEFLATED);
            for (ExportEntry entry : entries) {
                byte[] data = readEntryBytes(context, entry);
                ZipEntry ze = new ZipEntry(entry.archivePath);
                if (store) {
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    ze.setMethod(ZipEntry.STORED);
                    ze.setSize(data.length);
                    ze.setCompressedSize(data.length);
                    ze.setCrc(crc.getValue());
                }
                zos.putNextEntry(ze);
                zos.write(data);
                zos.closeEntry();
            }
        }
    }

    static void writeSingleFile7z(byte[] data, String entryName, File dest) throws Exception {
        ExportOptions opt = new ExportOptions();
        opt.format = "7z";
        opt.method = "deflate";
        opt.level = 6;
        write7z(null, Collections.singletonList(new ExportEntry(entryName, data)), opt, dest);
    }

    private static void write7z(Context context, List<ExportEntry> entries, ExportOptions opt, File dest) throws Exception {
        final String method = ("copy".equals(opt.method) || "store".equals(opt.method) || opt.level == 0)
                ? "copy" : ("bzip2".equals(opt.method) ? "bzip2" : "deflate");
        final byte[] codecId = "copy".equals(method) ? new byte[]{0x00}
                : ("bzip2".equals(method) ? new byte[]{0x04, 0x02, 0x02} : new byte[]{0x04, 0x01, 0x08});

        long solidLimit = solidBlockLimit(opt.blockSize);
        List<List<byte[]>> blockFileData = new ArrayList<>();
        List<List<String>> blockFileNames = new ArrayList<>();
        List<byte[]> curData = new ArrayList<>();
        List<String> curNames = new ArrayList<>();
        long curBytes = 0;

        for (ExportEntry entry : entries) {
            byte[] raw = readEntryBytes(context, entry);
            curData.add(raw);
            curNames.add(entry.archivePath);
            curBytes += raw.length;
            if (solidLimit > 0 && curBytes >= solidLimit) {
                blockFileData.add(curData);
                blockFileNames.add(curNames);
                curData = new ArrayList<>();
                curNames = new ArrayList<>();
                curBytes = 0;
            }
        }
        if (!curData.isEmpty()) {
            blockFileData.add(curData);
            blockFileNames.add(curNames);
        }

        int numFolders = blockFileData.size();
        long[] packSizes = new long[numFolders];
        long[] unpackSizes = new long[numFolders];
        List<byte[]> packedStreams = new ArrayList<>(numFolders);
        List<String> allNames = new ArrayList<>();
        List<Long> allCrcs = new ArrayList<>();

        for (int b = 0; b < numFolders; b++) {
            List<byte[]> fdata = blockFileData.get(b);
            List<String> fnames = blockFileNames.get(b);
            ByteArrayOutputStream rawBlock = new ByteArrayOutputStream();
            for (int i = 0; i < fdata.size(); i++) {
                byte[] d = fdata.get(i);
                rawBlock.write(d);
                allNames.add(fnames.get(i));
                CRC32 c = new CRC32();
                c.update(d);
                allCrcs.add(c.getValue());
            }
            byte[] uncompressed = rawBlock.toByteArray();
            unpackSizes[b] = uncompressed.length;
            byte[] compressed;
            if ("copy".equals(method)) {
                compressed = uncompressed;
            } else if ("bzip2".equals(method)) {
                ByteArrayOutputStream bzOut = new ByteArrayOutputStream();
                int bzLevel = Math.max(1, Math.min(9, opt.level));
                try (BZip2CompressorOutputStream bzos = new BZip2CompressorOutputStream(bzOut, bzLevel)) {
                    bzos.write(uncompressed);
                }
                compressed = bzOut.toByteArray();
            } else {
                compressed = deflateRaw(uncompressed, opt.level);
            }
            packSizes[b] = compressed.length;
            packedStreams.add(compressed);
        }

        // Build NextHeader
        ByteArrayOutputStream hdr = new ByteArrayOutputStream();
        hdr.write(0x01); // Header
        hdr.write(0x04); // MainStreamsInfo

        // PackInfo
        hdr.write(0x06);
        write7zUint64(hdr, 0); // PackPos
        write7zUint64(hdr, numFolders);
        hdr.write(0x09); // Size
        for (int b = 0; b < numFolders; b++) write7zUint64(hdr, packSizes[b]);
        hdr.write(0x00); // End PackInfo

        // UnpackInfo
        hdr.write(0x07);
        hdr.write(0x0B); // Folder
        write7zUint64(hdr, numFolders);
        hdr.write(0x00); // External = 0
        for (int b = 0; b < numFolders; b++) {
            write7zUint64(hdr, 1); // NumCoders
            hdr.write(codecId.length & 0x0F); // simple coder, no props
            hdr.write(codecId);
        }
        hdr.write(0x0C); // CodersUnpackSize
        for (int b = 0; b < numFolders; b++) write7zUint64(hdr, unpackSizes[b]);
        hdr.write(0x00); // End UnpackInfo

        // SubStreamsInfo
        hdr.write(0x08);
        hdr.write(0x0D); // NumUnpackStream
        for (int b = 0; b < numFolders; b++) write7zUint64(hdr, blockFileData.get(b).size());
        boolean hasMulti = false;
        for (int b = 0; b < numFolders; b++) if (blockFileData.get(b).size() > 1) { hasMulti = true; break; }
        if (hasMulti) {
            hdr.write(0x09); // Size
            for (int b = 0; b < numFolders; b++) {
                List<byte[]> fdata = blockFileData.get(b);
                for (int i = 0; i < fdata.size() - 1; i++) write7zUint64(hdr, fdata.get(i).length);
            }
        }
        hdr.write(0x0A); // CRC
        hdr.write(0x01); // AllAreDefined
        for (Long crc : allCrcs) writeLe32(hdr, crc);
        hdr.write(0x00); // End SubStreamsInfo
        hdr.write(0x00); // End MainStreamsInfo

        // FilesInfo
        hdr.write(0x05);
        write7zUint64(hdr, allNames.size());
        ByteArrayOutputStream namesSec = new ByteArrayOutputStream();
        namesSec.write(0x00); // External = 0
        for (String name : allNames) {
            byte[] utf16 = name.getBytes(StandardCharsets.UTF_16LE);
            namesSec.write(utf16);
            namesSec.write(0x00);
            namesSec.write(0x00);
        }
        byte[] namesBytes = namesSec.toByteArray();
        hdr.write(0x11); // Name property
        write7zUint64(hdr, namesBytes.length);
        hdr.write(namesBytes);

        // MTime property
        long fileTime = (System.currentTimeMillis() + 11644473600000L) * 10000L;
        ByteArrayOutputStream mtimeSec = new ByteArrayOutputStream();
        mtimeSec.write(0x01); // AllAreDefined
        mtimeSec.write(0x00); // External = 0
        for (int i = 0; i < allNames.size(); i++) writeLe64(mtimeSec, fileTime);
        byte[] mtimeBytes = mtimeSec.toByteArray();
        hdr.write(0x14);
        write7zUint64(hdr, mtimeBytes.length);
        hdr.write(mtimeBytes);

        hdr.write(0x00); // End FilesInfo
        hdr.write(0x00); // End Header

        byte[] nextHeader = hdr.toByteArray();
        long packedTotal = 0;
        for (long ps : packSizes) packedTotal += ps;

        CRC32 nextHdrCrc = new CRC32();
        nextHdrCrc.update(nextHeader);

        ByteArrayOutputStream startInfo = new ByteArrayOutputStream(20);
        writeLe64(startInfo, packedTotal);
        writeLe64(startInfo, nextHeader.length);
        writeLe32(startInfo, nextHdrCrc.getValue());
        byte[] startInfoBytes = startInfo.toByteArray();

        CRC32 startCrc = new CRC32();
        startCrc.update(startInfoBytes);

        try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(dest), blockBufferSize(opt.blockSize))) {
            out.write(new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C}); // 7z signature
            out.write(new byte[]{0x00, 0x04}); // version 0.4
            writeLe32(out, startCrc.getValue());
            out.write(startInfoBytes);
            for (byte[] ps : packedStreams) out.write(ps);
            out.write(nextHeader);
        }
    }

    private static void write7zUint64(OutputStream out, long value) throws IOException {
        int firstByteMask = 0x80;
        int len = 0;
        long temp = value;
        while (len < 8 && (temp >= (1L << (7 * (len + 1))) && len < 7)) {
            len++;
        }
        // Standard 7z variable-length UINT64 encoding
        for (int n = 0; n < 8; n++) {
            long limit = 1L << (7 * (n + 1));
            if (n == 8 || value < limit) {
                int prefix = 0;
                for (int k = 0; k < n; k++) prefix |= (0x80 >>> k);
                int firstByte = (int) ((value >>> (8 * n)) & 0xFF);
                out.write(prefix | firstByte);
                for (int k = 0; k < n; k++) {
                    out.write((int) ((value >>> (8 * k)) & 0xFF));
                }
                return;
            }
        }
        out.write(0xFF);
        writeLe64(out, value);
    }

    private static void writeLe64(OutputStream out, long v) throws IOException {
        writeLe32(out, v);
        writeLe32(out, v >>> 32);
    }

    /**
     * Writes a standards-compliant WinZip AES-256 (AE-2) or PKWARE ZipCrypto encrypted ZIP file.
     */
    private static void writeEncryptedZip(Context context, List<ExportEntry> entries, ExportOptions opt, File dest) throws Exception {
        boolean useZipCrypto = "zipcrypto".equals(opt.encryption);
        boolean compress = !"store".equals(opt.method) && opt.level > 0;
        byte[] pwBytes = new String(opt.password).getBytes(StandardCharsets.UTF_8);
        SecureRandom rng = new SecureRandom();

        ByteArrayOutputStream centralDir = new ByteArrayOutputStream();
        try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(dest), blockBufferSize(opt.blockSize))) {
            long offset = 0;
            for (ExportEntry entry : entries) {
                byte[] plain = readEntryBytes(context, entry);
                byte[] nameBytes = entry.archivePath.getBytes(StandardCharsets.UTF_8);

                byte[] payload;
                int compMethod;
                int headerMethod;
                long crcForHeader;
                byte[] extraField;

                byte[] prepared = compress ? deflateRaw(plain, opt.level) : plain;
                compMethod = compress ? 8 : 0;

                if (useZipCrypto) {
                    CRC32 crc = new CRC32();
                    crc.update(plain);
                    crcForHeader = crc.getValue();
                    headerMethod = compMethod;
                    extraField = new byte[0];
                    payload = encryptZipCrypto(prepared, pwBytes, crcForHeader, rng);
                } else {
                    crcForHeader = 0L; // AE-2 requires CRC=0 in ZIP header
                    headerMethod = 99;
                    extraField = new byte[] {
                            0x01, (byte) 0x99, // WinZip AES tag 0x9901
                            0x07, 0x00,        // Data size = 7
                            0x02, 0x00,        // AE-2 version
                            'A', 'E',          // Vendor ID
                            0x03,              // AES-256
                            (byte) (compMethod & 0xFF), (byte) ((compMethod >> 8) & 0xFF)
                    };
                    payload = encryptWinZipAes256(prepared, opt.password, rng);
                }

                // Local File Header
                ByteArrayOutputStream lfh = new ByteArrayOutputStream();
                writeLe32(lfh, 0x04034B50);
                writeLe16(lfh, useZipCrypto ? 20 : 51);
                writeLe16(lfh, 0x0001 | 0x0800); // Encrypted + UTF-8
                writeLe16(lfh, headerMethod);
                writeLe16(lfh, 0); // mod time
                writeLe16(lfh, 0x5421); // mod date
                writeLe32(lfh, crcForHeader);
                writeLe32(lfh, payload.length);
                writeLe32(lfh, plain.length);
                writeLe16(lfh, nameBytes.length);
                writeLe16(lfh, extraField.length);
                lfh.write(nameBytes);
                lfh.write(extraField);

                byte[] lfhBytes = lfh.toByteArray();
                out.write(lfhBytes);
                out.write(payload);

                // Central Directory Header
                writeLe32(centralDir, 0x02014B50);
                writeLe16(centralDir, useZipCrypto ? 20 : 51);
                writeLe16(centralDir, useZipCrypto ? 20 : 51);
                writeLe16(centralDir, 0x0001 | 0x0800);
                writeLe16(centralDir, headerMethod);
                writeLe16(centralDir, 0);
                writeLe16(centralDir, 0x5421);
                writeLe32(centralDir, crcForHeader);
                writeLe32(centralDir, payload.length);
                writeLe32(centralDir, plain.length);
                writeLe16(centralDir, nameBytes.length);
                writeLe16(centralDir, extraField.length);
                writeLe16(centralDir, 0); // comment len
                writeLe16(centralDir, 0); // disk start
                writeLe16(centralDir, 0); // internal attr
                writeLe32(centralDir, 0); // external attr
                writeLe32(centralDir, offset);
                centralDir.write(nameBytes);
                centralDir.write(extraField);

                offset += lfhBytes.length + payload.length;
            }

            byte[] cdBytes = centralDir.toByteArray();
            out.write(cdBytes);

            // End of Central Directory
            ByteArrayOutputStream eocd = new ByteArrayOutputStream();
            writeLe32(eocd, 0x06054B50);
            writeLe16(eocd, 0);
            writeLe16(eocd, 0);
            writeLe16(eocd, entries.size());
            writeLe16(eocd, entries.size());
            writeLe32(eocd, cdBytes.length);
            writeLe32(eocd, offset);
            writeLe16(eocd, 0);
            out.write(eocd.toByteArray());
        }
    }

    private static byte[] encryptWinZipAes256(byte[] data, char[] password, SecureRandom rng) throws Exception {
        byte[] salt = new byte[16];
        rng.nextBytes(salt);
        PBEKeySpec spec = new PBEKeySpec(password, salt, 1000, 66 * 8);
        byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        byte[] aesKey = Arrays.copyOfRange(derived, 0, 32);
        byte[] macKey = Arrays.copyOfRange(derived, 32, 64);
        byte[] pwVerifier = Arrays.copyOfRange(derived, 64, 66);

        Cipher ecb = Cipher.getInstance("AES/ECB/NoPadding");
        ecb.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"));

        byte[] ciphertext = new byte[data.length];
        byte[] counter = new byte[16];
        byte[] keystream = new byte[16];
        for (int pos = 0; pos < data.length; pos += 16) {
            // Increment 128-bit little-endian counter starting at 1
            for (int c = 0; c < 16; c++) {
                counter[c]++;
                if (counter[c] != 0) break;
            }
            ecb.doFinal(counter, 0, 16, keystream, 0);
            int len = Math.min(16, data.length - pos);
            for (int j = 0; j < len; j++) {
                ciphertext[pos + j] = (byte) (data[pos + j] ^ keystream[j]);
            }
        }

        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(macKey, "HmacSHA1"));
        byte[] auth = Arrays.copyOfRange(mac.doFinal(ciphertext), 0, 10);

        ByteArrayOutputStream out = new ByteArrayOutputStream(16 + 2 + ciphertext.length + 10);
        out.write(salt);
        out.write(pwVerifier);
        out.write(ciphertext);
        out.write(auth);
        return out.toByteArray();
    }

    private static byte[] encryptZipCrypto(byte[] data, byte[] pwBytes, long crc32, SecureRandom rng) {
        int[] keys = {0x12345678, 0x23456789, 0x34567890};
        for (byte b : pwBytes) zipCryptoUpdate(keys, b);

        byte[] header = new byte[12];
        rng.nextBytes(header);
        header[11] = (byte) ((crc32 >>> 24) & 0xFF);

        byte[] out = new byte[12 + data.length];
        for (int i = 0; i < 12; i++) {
            int k = zipCryptoStreamByte(keys);
            zipCryptoUpdate(keys, header[i]);
            out[i] = (byte) (header[i] ^ k);
        }
        for (int i = 0; i < data.length; i++) {
            int k = zipCryptoStreamByte(keys);
            zipCryptoUpdate(keys, data[i]);
            out[12 + i] = (byte) (data[i] ^ k);
        }
        return out;
    }

    private static final int[] ZIP_CRC_TABLE = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int c = i;
            for (int j = 0; j < 8; j++) c = (c & 1) != 0 ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
            ZIP_CRC_TABLE[i] = c;
        }
    }
    private static void zipCryptoUpdate(int[] keys, byte b) {
        keys[0] = (keys[0] >>> 8) ^ ZIP_CRC_TABLE[(keys[0] ^ (b & 0xFF)) & 0xFF];
        keys[1] = keys[1] + (keys[0] & 0xFF);
        keys[1] = keys[1] * 134775813 + 1;
        keys[2] = (keys[2] >>> 8) ^ ZIP_CRC_TABLE[(keys[2] ^ ((keys[1] >>> 24) & 0xFF)) & 0xFF];
    }
    private static int zipCryptoStreamByte(int[] keys) {
        int temp = (keys[2] | 2) & 0xFFFF;
        return ((temp * (temp ^ 1)) >>> 8) & 0xFF;
    }

    private static byte[] deflateRaw(byte[] input, int level) {
        Deflater deflater = new Deflater(level, true);
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, input.length / 2));
        byte[] buf = new byte[8192];
        while (!deflater.finished()) {
            int n = deflater.deflate(buf);
            if (n > 0) out.write(buf, 0, n);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static List<File> splitFile(File source, long partSize) throws IOException {
        List<File> parts = new ArrayList<>();
        byte[] buf = new byte[64 * 1024];
        try (InputStream in = new FileInputStream(source)) {
            int idx = 1;
            long written = 0;
            FileOutputStream fos = null;
            try {
                while (true) {
                    if (fos == null) {
                        File part = new File(source.getParentFile(),
                                String.format(Locale.US, "%s.%03d", source.getName(), idx++));
                        parts.add(part);
                        fos = new FileOutputStream(part);
                        written = 0;
                    }
                    int maxRead = (int) Math.min(buf.length, partSize - written);
                    int n = in.read(buf, 0, maxRead);
                    if (n < 0) break;
                    fos.write(buf, 0, n);
                    written += n;
                    if (written >= partSize) {
                        fos.close();
                        fos = null;
                    }
                }
            } finally {
                if (fos != null) fos.close();
            }
        }
        return parts;
    }

    private static byte[] readEntryBytes(Context context, ExportEntry entry) throws Exception {
        if (entry.inlineBytes != null) return entry.inlineBytes;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        WebAttachmentStorage.copyPlainToStream(context, entry.encryptedFile, out);
        return out.toByteArray();
    }

    private static File safeFile(Context context, String path) {
        if (path == null || path.trim().isEmpty()) return null;
        try {
            File target = new File(path).getCanonicalFile();
            File dir = WebAttachmentStorage.attachmentDirectory(context).getCanonicalFile();
            if (!target.getPath().startsWith(dir.getPath() + File.separator) || !target.isFile()) return null;
            return target;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int blockBufferSize(String blockSize) {
        if ("1mb".equals(blockSize)) return 256 * 1024;
        if ("4mb".equals(blockSize) || "16mb".equals(blockSize) || "64mb".equals(blockSize)) return 512 * 1024;
        return 64 * 1024;
    }

    private static long solidBlockLimit(String blockSize) {
        if ("non-solid".equals(blockSize)) return 1L;
        if ("1mb".equals(blockSize)) return 1024L * 1024L;
        if ("4mb".equals(blockSize)) return 4L * 1024L * 1024L;
        if ("16mb".equals(blockSize)) return 16L * 1024L * 1024L;
        if ("64mb".equals(blockSize)) return 64L * 1024L * 1024L;
        return 0L; // solid
    }

    private static String uniquePath(Set<String> used, String candidate) {
        if (used.add(candidate)) return candidate;
        int slash = candidate.lastIndexOf('/');
        String dir = slash >= 0 ? candidate.substring(0, slash + 1) : "";
        String file = slash >= 0 ? candidate.substring(slash + 1) : candidate;
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        String ext = dot > 0 ? file.substring(dot) : "";
        int i = 2;
        while (true) {
            String next = dir + base + " (" + i++ + ")" + ext;
            if (used.add(next)) return next;
        }
    }

    private static String sanitizeName(String value) {
        return value == null ? "" : value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
    }

    private static String optStr(JSONObject obj, String key, String fallback) {
        String val = obj.optString(key, fallback);
        return val == null || val.trim().isEmpty() ? fallback : val.trim();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String repeat(char c, int n) {
        char[] arr = new char[Math.max(0, n)];
        Arrays.fill(arr, c);
        return new String(arr);
    }

    private static void annotateArchivePaths(JSONArray arr, java.util.Map<String, String> map, boolean isFolder) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            if (isFolder) {
                JSONObject cover = obj.optJSONObject("cover");
                if (cover != null && map.containsKey(cover.optString("path"))) {
                    try { cover.put("archivePath", map.get(cover.optString("path"))); } catch (Exception ignored) { }
                }
                JSONArray atts = obj.optJSONArray("attachments");
                if (atts != null) {
                    for (int j = 0; j < atts.length(); j++) {
                        JSONObject a = atts.optJSONObject(j);
                        if (a != null && map.containsKey(a.optString("path"))) {
                            try { a.put("archivePath", map.get(a.optString("path"))); } catch (Exception ignored) { }
                        }
                    }
                }
            } else {
                JSONObject feat = obj.optJSONObject("featureImage");
                if (feat != null && map.containsKey(feat.optString("path"))) {
                    try { feat.put("archivePath", map.get(feat.optString("path"))); } catch (Exception ignored) { }
                }
                JSONArray assets = obj.optJSONArray("assets");
                if (assets != null) {
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.optJSONObject(j);
                        if (a != null && map.containsKey(a.optString("path"))) {
                            try { a.put("archivePath", map.get(a.optString("path"))); } catch (Exception ignored) { }
                        }
                    }
                }
            }
        }
    }

    /** Fast password verifier reading only the encryption header (WinZip AES PWVV or ZipCrypto 12-byte header) so huge archives never OOM during inspection. */
    static void verifyZipEntryPassword(File zipFile, String targetNormRel, char[] password) throws Exception {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("This ZIP archive is password-protected. Enter the password first.");
        }
        try (org.apache.commons.compress.archivers.zip.ZipFile zf = new org.apache.commons.compress.archivers.zip.ZipFile(zipFile)) {
            Enumeration<org.apache.commons.compress.archivers.zip.ZipArchiveEntry> en = zf.getEntries();
            while (en.hasMoreElements()) {
                org.apache.commons.compress.archivers.zip.ZipArchiveEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                String norm = ze.getName().replace('\\', '/').replaceAll("^/+", "");
                if (!norm.equals(targetNormRel)) continue;
                if (!ze.getGeneralPurposeBit().usesEncryption()) return;
                int method = ze.getMethod();
                if (method == 99) {
                    int[] aesMeta = parseWinZipAesMeta(ze.getExtra());
                    int strength = aesMeta[1];
                    int saltLen = (strength == 1) ? 8 : (strength == 2 ? 12 : 16);
                    int keyLen = (strength == 1) ? 16 : (strength == 2 ? 24 : 32);
                    byte[] hdr = readUpToStreamBytes(zf.getRawInputStream(ze), saltLen + 2);
                    if (hdr.length < saltLen + 2) throw new IllegalArgumentException("Encrypted ZIP entry is corrupt.");
                    byte[] salt = Arrays.copyOfRange(hdr, 0, saltLen);
                    PBEKeySpec spec = new PBEKeySpec(password, salt, 1000, (keyLen * 2 + 2) * 8);
                    byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
                    if (derived[keyLen * 2] != hdr[saltLen] || derived[keyLen * 2 + 1] != hdr[saltLen + 1]) {
                        throw new IllegalArgumentException("Incorrect ZIP password.");
                    }
                    return;
                }
                // ZipCrypto: check 12-byte header against UTF-8 and ISO-8859-1 encodings; fall back to full stream CRC verify if tiny & uses Data Descriptor
                long cSize = ze.getCompressedSize();
                if (cSize >= 0 && cSize <= 256L * 1024L) {
                    readCommonsZipEntryBytes(zf, ze, password);
                    return;
                }
                byte[] hdr = readUpToStreamBytes(zf.getRawInputStream(ze), 12);
                if (hdr.length < 12) throw new IllegalArgumentException("Encrypted ZIP entry is corrupt.");
                String pwStr = new String(password);
                if (!checkZipCryptoHeader(hdr, pwStr.getBytes(StandardCharsets.UTF_8), ze.getCrc(), ze.getTime(), ze.getGeneralPurposeBit().usesDataDescriptor())
                        && !checkZipCryptoHeader(hdr, pwStr.getBytes(StandardCharsets.ISO_8859_1), ze.getCrc(), ze.getTime(), ze.getGeneralPurposeBit().usesDataDescriptor())) {
                    throw new IllegalArgumentException("Incorrect ZIP password.");
                }
                return;
            }
        }
    }

    private static byte[] readUpToStreamBytes(InputStream in, int maxBytes) throws IOException {
        if (in == null) throw new IOException("Cannot access encrypted entry stream.");
        try (InputStream is = in) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(16, maxBytes));
            byte[] buf = new byte[Math.min(4096, Math.max(64, maxBytes))];
            int total = 0;
            while (total < maxBytes) {
                int r = is.read(buf, 0, Math.min(buf.length, maxBytes - total));
                if (r < 0) break;
                if (r > 0) {
                    baos.write(buf, 0, r);
                    total += r;
                }
            }
            return baos.toByteArray();
        }
    }

    private static boolean checkZipCryptoHeader(byte[] payload, byte[] pwBytes, long crc, long dosTime, boolean usesDd) {
        if (payload == null || payload.length < 12) return false;
        int[] keys = {0x12345678, 0x23456789, 0x34567890};
        for (byte b : pwBytes) zipCryptoUpdate(keys, b);
        byte last = 0;
        for (int i = 0; i < 12; i++) {
            int k = zipCryptoStreamByte(keys);
            last = (byte) (payload[i] ^ k);
            zipCryptoUpdate(keys, last);
        }
        int lastByte = last & 0xFF;
        int crcHigh = (int) ((crc >>> 24) & 0xFF);
        int dosTimeCheck = (int) ((zipMillisToDosTime(dosTime) >>> 8) & 0xFF);
        return lastByte == crcHigh || (usesDd && lastByte == dosTimeCheck);
    }

    /** Streams single entry bytes from standard, WinZip AES, or ZipCrypto ZIP archives without loading whole file into RAM. */
    static byte[] extractSingleZipEntry(File zipFile, String targetNormRel, char[] password) throws Exception {
        try (org.apache.commons.compress.archivers.zip.ZipFile zf = new org.apache.commons.compress.archivers.zip.ZipFile(zipFile)) {
            Enumeration<org.apache.commons.compress.archivers.zip.ZipArchiveEntry> en = zf.getEntries();
            while (en.hasMoreElements()) {
                org.apache.commons.compress.archivers.zip.ZipArchiveEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                String norm = ze.getName().replace('\\', '/').replaceAll("^/+", "");
                if (!norm.equals(targetNormRel)) continue;
                return readCommonsZipEntryBytes(zf, ze, password);
            }
        }
        throw new IllegalArgumentException("Entry not found inside ZIP archive.");
    }

    /** Reads all entries from standard, WinZip AES-128/192/256, or ZipCrypto ZIP archives via Central Directory streaming. */
    static java.util.Map<String, byte[]> extractZipEntries(File zipFile, char[] password) throws Exception {
        java.util.Map<String, byte[]> out = new java.util.LinkedHashMap<>();
        try (org.apache.commons.compress.archivers.zip.ZipFile zf = new org.apache.commons.compress.archivers.zip.ZipFile(zipFile)) {
            Enumeration<org.apache.commons.compress.archivers.zip.ZipArchiveEntry> en = zf.getEntries();
            while (en.hasMoreElements()) {
                org.apache.commons.compress.archivers.zip.ZipArchiveEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                out.put(ze.getName(), readCommonsZipEntryBytes(zf, ze, password));
            }
            return out;
        }
    }

    private static byte[] readCommonsZipEntryBytes(
            org.apache.commons.compress.archivers.zip.ZipFile zf,
            org.apache.commons.compress.archivers.zip.ZipArchiveEntry ze,
            char[] password) throws Exception {
        if (!ze.getGeneralPurposeBit().usesEncryption()) {
            try (InputStream is = zf.getInputStream(ze)) {
                return readAllStreamBytes(is);
            }
        }
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("This ZIP archive is password-protected. Enter the password first.");
        }
        byte[] rawData;
        try (InputStream rawIn = zf.getRawInputStream(ze)) {
            if (rawIn == null) throw new IOException("Cannot access encrypted entry stream.");
            rawData = readAllStreamBytes(rawIn);
        }
        int method = ze.getMethod();
        if (method == 99) {
            int[] aesMeta = parseWinZipAesMeta(ze.getExtra());
            byte[] dec = decryptWinZipAes(rawData, password, aesMeta[1]);
            return aesMeta[0] == 8 ? inflateRaw(dec) : dec;
        }
        String pwStr = new String(password);
        byte[][] encCandidates = new byte[][]{
                pwStr.getBytes(StandardCharsets.UTF_8),
                pwStr.getBytes(StandardCharsets.ISO_8859_1)
        };
        boolean usesDd = ze.getGeneralPurposeBit().usesDataDescriptor();
        for (int pass = 0; pass < encCandidates.length; pass++) {
            try {
                byte[] dec = decryptZipCryptoStrict(rawData, encCandidates[pass], ze.getCrc(), ze.getTime(), usesDd, true);
                return method == 8 ? inflateRaw(dec) : dec;
            } catch (IllegalArgumentException ignoredHeader) { }
        }
        // Fallback when 3rd-party ZIP uses bit-3 Data Descriptor with non-local DOS timestamp: decrypt & verify inflated CRC32
        if (usesDd && ze.getCrc() >= 0) {
            for (int pass = 0; pass < encCandidates.length; pass++) {
                try {
                    byte[] dec = decryptZipCryptoStrict(rawData, encCandidates[pass], ze.getCrc(), ze.getTime(), true, false);
                    byte[] plain = (method == 8) ? inflateRaw(dec) : dec;
                    java.util.zip.CRC32 crcCalc = new java.util.zip.CRC32();
                    crcCalc.update(plain);
                    if (crcCalc.getValue() == ze.getCrc()) return plain;
                } catch (Exception ignored) { }
            }
        }
        throw new IllegalArgumentException("Incorrect ZIP password.");
    }

    private static byte[] decryptZipCryptoStrict(byte[] payload, byte[] pwBytes, long crc, long dosTime, boolean usesDd, boolean enforceHeader) {
        if (payload.length < 12) throw new IllegalArgumentException("Encrypted ZIP entry is corrupt.");
        int[] keys = {0x12345678, 0x23456789, 0x34567890};
        for (byte b : pwBytes) zipCryptoUpdate(keys, b);
        byte last = 0;
        for (int i = 0; i < 12; i++) {
            int k = zipCryptoStreamByte(keys);
            last = (byte) (payload[i] ^ k);
            zipCryptoUpdate(keys, last);
        }
        int lastByte = last & 0xFF;
        int crcHigh = (int) ((crc >>> 24) & 0xFF);
        int dosTimeCheck = (int) ((zipMillisToDosTime(dosTime) >>> 8) & 0xFF);
        if (enforceHeader && lastByte != crcHigh && !(usesDd && lastByte == dosTimeCheck)) {
            throw new IllegalArgumentException("Incorrect ZIP password.");
        }
        byte[] out = new byte[payload.length - 12];
        for (int i = 12; i < payload.length; i++) {
            int k = zipCryptoStreamByte(keys);
            byte dec = (byte) (payload[i] ^ k);
            zipCryptoUpdate(keys, dec);
            out[i - 12] = dec;
        }
        return out;
    }

    private static byte[] readAllStreamBytes(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) >= 0) if (n > 0) baos.write(buf, 0, n);
        return baos.toByteArray();
    }

    private static int[] parseWinZipAesMeta(byte[] extra) {
        int compMethod = 8;
        int strength = 3; // 1=128, 2=192, 3=256
        if (extra != null) {
            int i = 0;
            while (i + 4 <= extra.length) {
                int tag = le16(extra, i);
                int sz = le16(extra, i + 2);
                if (tag == 0x9901 && sz >= 7 && i + 4 + sz <= extra.length) {
                    strength = extra[i + 8] & 0xFF;
                    compMethod = le16(extra, i + 9);
                    break;
                }
                i += 4 + sz;
            }
        }
        return new int[]{compMethod, strength};
    }

    private static byte[] decryptWinZipAes(byte[] payload, char[] password, int strength) throws Exception {
        int saltLen = (strength == 1) ? 8 : (strength == 2 ? 12 : 16);
        int keyLen = (strength == 1) ? 16 : (strength == 2 ? 24 : 32);
        if (payload.length < saltLen + 12) throw new IllegalArgumentException("Encrypted ZIP entry is corrupt.");
        byte[] salt = Arrays.copyOfRange(payload, 0, saltLen);
        byte[] pwvv = Arrays.copyOfRange(payload, saltLen, saltLen + 2);
        byte[] ct = Arrays.copyOfRange(payload, saltLen + 2, payload.length - 10);
        byte[] auth = Arrays.copyOfRange(payload, payload.length - 10, payload.length);

        PBEKeySpec spec = new PBEKeySpec(password, salt, 1000, (keyLen * 2 + 2) * 8);
        byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        byte[] aesKey = Arrays.copyOfRange(derived, 0, keyLen);
        byte[] macKey = Arrays.copyOfRange(derived, keyLen, keyLen * 2);
        if (derived[keyLen * 2] != pwvv[0] || derived[keyLen * 2 + 1] != pwvv[1]) {
            throw new IllegalArgumentException("Incorrect ZIP password.");
        }
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(macKey, "HmacSHA1"));
        byte[] calcAuth = Arrays.copyOfRange(mac.doFinal(ct), 0, 10);
        if (!Arrays.equals(calcAuth, auth)) throw new IllegalArgumentException("Incorrect ZIP password or damaged archive.");
        Cipher ecb = Cipher.getInstance("AES/ECB/NoPadding");
        ecb.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"));
        byte[] plain = new byte[ct.length];
        byte[] counter = new byte[16];
        byte[] keystream = new byte[16];
        for (int pos = 0; pos < ct.length; pos += 16) {
            for (int c = 0; c < 16; c++) { counter[c]++; if (counter[c] != 0) break; }
            ecb.doFinal(counter, 0, 16, keystream, 0);
            int len = Math.min(16, ct.length - pos);
            for (int j = 0; j < len; j++) plain[pos + j] = (byte) (ct[pos + j] ^ keystream[j]);
        }
        return plain;
    }

    private static long zipMillisToDosTime(long timeMs) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(timeMs);
        int hr = cal.get(java.util.Calendar.HOUR_OF_DAY);
        int min = cal.get(java.util.Calendar.MINUTE);
        int sec = cal.get(java.util.Calendar.SECOND) >> 1;
        return ((hr << 11) | (min << 5) | sec) & 0xFFFFL;
    }

    private static byte[] inflateRaw(byte[] input) throws Exception {
        java.util.zip.Inflater inf = new java.util.zip.Inflater(true);
        inf.setInput(input);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, input.length * 2));
        byte[] buf = new byte[8192];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n > 0) out.write(buf, 0, n);
                else if (inf.needsInput() || inf.needsDictionary()) break;
            }
        } finally {
            inf.end();
        }
        return out.toByteArray();
    }

    private static int le16(byte[] b, int o) { return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8); }
    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }

    private static void writeLe16(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeLe32(OutputStream out, long v) throws IOException {
        out.write((int) (v & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 24) & 0xFF));
    }
}
