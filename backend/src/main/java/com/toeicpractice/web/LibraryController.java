package com.toeicpractice.web;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.toeicpractice.domain.QuestionReport;
import com.toeicpractice.domain.SourceFile;
import com.toeicpractice.importing.ImportService;
import com.toeicpractice.importing.LibraryService;
import com.toeicpractice.pdf.FileStorageService;
import com.toeicpractice.pdf.PdfService;
import com.toeicpractice.repo.SourceFileRepository;

@RestController
@RequestMapping("/api")
public class LibraryController {

    private final LibraryService library;
    private final ImportService imports;
    private final FileStorageService storage;
    private final PdfService pdf;
    private final SourceFileRepository files;

    public LibraryController(LibraryService library, ImportService imports, FileStorageService storage,
            PdfService pdf, SourceFileRepository files) {
        this.library = library;
        this.imports = imports;
        this.storage = storage;
        this.pdf = pdf;
        this.files = files;
    }

    public record FileView(Long id, String name, String mimeType, Integer pageCount, long sizeBytes) {
        static FileView of(SourceFile f) {
            return new FileView(f.id, f.originalName, f.mimeType, f.pageCount, f.sizeBytes);
        }
    }

    // ---- Books ----

    @GetMapping("/books")
    public List<LibraryService.BookView> books() {
        return library.listBooks();
    }

    @PostMapping("/books")
    public LibraryService.BookView createBook(@RequestBody LibraryService.BookInput in) {
        return library.createBook(in);
    }

    // ---- Files ----

    @PostMapping(path = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FileView upload(@RequestParam("file") MultipartFile file) throws IOException {
        return FileView.of(storage.store(file));
    }

    @GetMapping("/files")
    public List<FileView> listFiles() {
        return files.findAll().stream().map(FileView::of).toList();
    }

    @GetMapping("/files/{id}/pages/{page}")
    public ResponseEntity<Resource> pageImage(@PathVariable Long id, @PathVariable int page) throws IOException {
        SourceFile f = files.findById(id).orElseThrow(() -> ApiException.notFound("file"));
        // On hosts with an ephemeral disk (Render free) uploads vanish on redeploy; the questions stay in the DB.
        if (!java.nio.file.Files.exists(storage.pathOf(f))) {
            throw new ApiException(404, "File gốc không còn trên máy chủ này (ổ đĩa tạm). Trang gốc chỉ xem được ở bản chạy local.");
        }
        Path image;
        if (f.isPdf()) {
            if (page < 1 || page > f.pageCount) {
                throw ApiException.notFound("trang " + page);
            }
            image = pdf.renderPage(storage.pathOf(f), page, storage.pageImagePath(f.id, page));
        } else {
            image = storage.pathOf(f);
        }
        MediaType type = f.isPdf() ? MediaType.IMAGE_PNG : MediaType.parseMediaType(f.mimeType);
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noCache())
                .body(new FileSystemResource(image));
    }

    // ---- Import ----

    @PostMapping("/imports")
    public Map<String, List<Long>> startImport(@RequestBody ImportService.ImportRequest req) {
        List<Long> jobIds = imports.createJobs(req);
        imports.enqueue(jobIds);
        return Map.of("jobIds", jobIds);
    }

    @GetMapping("/imports/jobs")
    public List<LibraryService.JobView> jobs() {
        return library.listJobs();
    }

    @PostMapping("/imports/jobs/{id}/retry")
    public Map<String, Long> retry(@PathVariable Long id) {
        Long newJob = imports.retry(id);
        imports.enqueue(List.of(newJob));
        return Map.of("jobId", newJob);
    }

    @PostMapping("/imports/jobs/retry-failed")
    public Map<String, List<Long>> retryAllFailed() {
        List<Long> jobIds = imports.retryAllFailed();
        imports.enqueue(jobIds);
        return Map.of("jobIds", jobIds);
    }

    // ---- Review ----

    @GetMapping("/tests/{id}")
    public LibraryService.TestDetail test(@PathVariable Long id) {
        return library.testDetail(id);
    }

    @PostMapping("/tests/{id}/publish")
    public void publish(@PathVariable Long id) {
        library.setPublished(id, true);
    }

    @PostMapping("/tests/{id}/unpublish")
    public void unpublish(@PathVariable Long id) {
        library.setPublished(id, false);
    }

    @PutMapping("/groups/{id}")
    public void updateGroup(@PathVariable Long id, @RequestBody LibraryService.GroupInput in) {
        library.updateGroup(id, in);
    }

    @PutMapping("/questions/{id}")
    public LibraryService.QuestionView updateQuestion(@PathVariable Long id,
            @RequestBody LibraryService.QuestionInput in) {
        return library.updateQuestion(id, in);
    }

    // ---- Hand-made sections ----

    @PostMapping("/tests/{id}/groups")
    public Map<String, Long> createGroup(@PathVariable Long id, @RequestBody LibraryService.NewGroupInput in) {
        return Map.of("groupId", library.createGroup(id, in));
    }

    @PostMapping("/groups/{id}/questions")
    public LibraryService.QuestionView addQuestion(@PathVariable Long id,
            @RequestBody LibraryService.NewQuestionInput in) {
        return library.addQuestionToGroup(id, in);
    }

    @DeleteMapping("/groups/{id}")
    public void deleteGroup(@PathVariable Long id) {
        library.deleteGroup(id);
    }

    @DeleteMapping("/questions/{id}")
    public void deleteQuestion(@PathVariable Long id) {
        library.deleteQuestion(id);
    }

    // ---- Reports ----

    @PostMapping("/questions/{id}/reports")
    public LibraryService.ReportView report(@PathVariable Long id, @RequestBody LibraryService.ReportInput in) {
        return library.createReport(id, in);
    }

    @PostMapping("/reports/{id}/resolve")
    public void resolveReport(@PathVariable Long id) {
        library.setReportStatus(id, QuestionReport.Status.RESOLVED);
    }

    @PostMapping("/reports/{id}/reopen")
    public void reopenReport(@PathVariable Long id) {
        library.setReportStatus(id, QuestionReport.Status.OPEN);
    }
}
