package com.toeicpractice.pdf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.toeicpractice.config.AppProperties;
import com.toeicpractice.domain.SourceFile;
import com.toeicpractice.repo.SourceFileRepository;
import com.toeicpractice.web.ApiException;

@Service
public class FileStorageService {

    private final Path root;
    private final SourceFileRepository files;
    private final PdfService pdfService;

    public FileStorageService(AppProperties props, SourceFileRepository files, PdfService pdfService) throws IOException {
        this.root = Path.of(props.storageDir()).toAbsolutePath().normalize();
        Files.createDirectories(root.resolve("files"));
        Files.createDirectories(root.resolve("pages"));
        this.files = files;
        this.pdfService = pdfService;
    }

    @Transactional
    public SourceFile store(MultipartFile upload) throws IOException {
        String name = upload.getOriginalFilename() == null ? "upload" : upload.getOriginalFilename();
        String mime = detectMime(name);
        Path target = root.resolve("files").resolve(UUID.randomUUID() + extension(name));
        try (InputStream in = upload.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        SourceFile f = new SourceFile();
        f.originalName = name;
        f.storedPath = root.relativize(target).toString().replace('\\', '/');
        f.mimeType = mime;
        f.sizeBytes = Files.size(target);
        if (f.isPdf()) {
            f.pageCount = pdfService.pageCount(target);
        }
        return files.save(f);
    }

    public Path pathOf(SourceFile f) {
        return root.resolve(f.storedPath);
    }

    public Path pageImagePath(long fileId, int page) {
        return root.resolve("pages").resolve(fileId + "").resolve(page + ".png");
    }

    private static String detectMime(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".webp")) return "image/webp";
        throw new ApiException(400, "Chỉ hỗ trợ file PDF, PNG, JPG, WEBP: " + name);
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }
}
