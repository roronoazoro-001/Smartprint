package com.smartprint.util;

import com.smartprint.config.AppConfig;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Validates PDF files using Apache PDFBox, computes SHA-256 hashes, parses page ranges,
 * and stores uploaded documents in an application-managed directory.
 */
public final class FileStorageUtil {
    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private FileStorageUtil() {
    }

    public static PdfMetadata validateAndStorePdf(File sourceFile) throws IOException {
        if (sourceFile == null || !sourceFile.exists() || !sourceFile.isFile()) {
            throw new IOException("Selected file does not exist.");
        }
        String originalName = sourceFile.getName();
        if (!originalName.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Only PDF documents (.pdf) are supported.");
        }
        if (sourceFile.length() == 0) {
            throw new IllegalArgumentException("Selected PDF file is empty (0 bytes).");
        }

        int pageCount;
        try (PDDocument doc = Loader.loadPDF(sourceFile)) {
            pageCount = doc.getNumberOfPages();
            if (pageCount <= 0) {
                throw new IllegalArgumentException("PDF document contains zero pages.");
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid or corrupted PDF file: " + e.getMessage(), e);
        }

        String sha256 = computeSha256(sourceFile.toPath());
        Path uploadsDir = AppConfig.getUploadsDirectory();
        Files.createDirectories(uploadsDir);

        String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String storedFileName = TS_FORMAT.format(LocalDateTime.now()) + "_"
                + UUID.randomUUID().toString().substring(0, 8) + "_" + safeName;
        Path targetPath = uploadsDir.resolve(storedFileName);
        Files.copy(sourceFile.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);

        return new PdfMetadata(
                originalName,
                targetPath.toString(),
                sha256,
                sourceFile.length(),
                pageCount
        );
    }

    public static int inspectPdfPageCount(Path pdfPath) throws IOException {
        if (pdfPath == null || !Files.exists(pdfPath)) {
            throw new IOException("PDF file missing: " + pdfPath);
        }
        try (PDDocument doc = Loader.loadPDF(pdfPath.toFile())) {
            return doc.getNumberOfPages();
        }
    }

    public static List<Integer> parsePageRange(String pageRange, int totalPages) {
        List<Integer> pages = new ArrayList<>();
        if (pageRange == null || pageRange.isBlank() || "ALL".equalsIgnoreCase(pageRange.trim())) {
            for (int i = 1; i <= totalPages; i++) {
                pages.add(i);
            }
            return pages;
        }
        Set<Integer> unique = new LinkedHashSet<>();
        String[] parts = pageRange.split(",");
        for (String raw : parts) {
            String token = raw.trim();
            if (token.isEmpty()) {
                continue;
            }
            if (token.contains("-")) {
                String[] bounds = token.split("-", -1);
                if (bounds.length != 2) {
                    throw new IllegalArgumentException("Invalid page range segment: '" + token + "'");
                }
                int start = parsePositiveInt(bounds[0].trim(), token);
                int end = parsePositiveInt(bounds[1].trim(), token);
                if (start > end || end > totalPages) {
                    throw new IllegalArgumentException("Page range '" + token + "' exceeds document pages (1-" + totalPages + ").");
                }
                for (int p = start; p <= end; p++) {
                    unique.add(p);
                }
            } else {
                int page = parsePositiveInt(token, token);
                if (page > totalPages) {
                    throw new IllegalArgumentException("Page " + page + " exceeds document page count (" + totalPages + ").");
                }
                unique.add(page);
            }
        }
        if (unique.isEmpty()) {
            throw new IllegalArgumentException("Page range resolved to zero pages.");
        }
        pages.addAll(unique);
        return pages;
    }

    private static int parsePositiveInt(String str, String fullToken) {
        try {
            int val = Integer.parseInt(str);
            if (val < 1) {
                throw new IllegalArgumentException("Page numbers must be >= 1 in '" + fullToken + "'");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid page number '" + str + "' in range '" + fullToken + "'");
        }
    }

    public static String computeSha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buf = new byte[8192];
                int read;
                while ((read = in.read(buf)) != -1) {
                    digest.update(buf, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public record PdfMetadata(
            String originalName,
            String storedFilePath,
            String sha256Hash,
            long fileSizeBytes,
            int pageCount
    ) {
    }
}
