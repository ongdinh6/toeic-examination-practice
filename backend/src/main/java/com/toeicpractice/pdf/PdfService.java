package com.toeicpractice.pdf;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

@Service
public class PdfService {

    private static final float PAGE_IMAGE_DPI = 110f;

    public int pageCount(Path pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            return doc.getNumberOfPages();
        }
    }

    /** Copies pages [from, to] (1-based, inclusive) into a new, smaller PDF. */
    public byte[] extractPages(Path pdf, int from, int to) throws IOException {
        try (PDDocument src = Loader.loadPDF(pdf.toFile()); PDDocument out = new PDDocument()) {
            int last = Math.min(to, src.getNumberOfPages());
            if (from < 1 || from > last) {
                throw new IllegalArgumentException("Trang " + from + "-" + to + " nằm ngoài file (" + src.getNumberOfPages() + " trang)");
            }
            for (int p = from; p <= last; p++) {
                PDPage page = src.getPage(p - 1);
                // Link annotations point at other pages; saving them would drag those pages (and their
                // images) into the output. A 28-page test grew to 87 MB this way.
                page.getCOSObject().removeItem(COSName.ANNOTS);
                page.getCOSObject().removeItem(COSName.B);
                out.importPage(page);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            out.save(bytes);
            return bytes.toByteArray();
        }
    }

    /**
     * Renders one page to a PNG, caching it on disk. Synchronized because big books
     * are slow to open and PDFBox documents are not thread-safe.
     */
    public synchronized Path renderPage(Path pdf, int page, Path cacheFile) throws IOException {
        if (Files.exists(cacheFile)) {
            return cacheFile;
        }
        Files.createDirectories(cacheFile.getParent());
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            BufferedImage image = new PDFRenderer(doc).renderImageWithDPI(page - 1, PAGE_IMAGE_DPI, ImageType.RGB);
            Path tmp = cacheFile.resolveSibling(cacheFile.getFileName() + ".tmp");
            ImageIO.write(image, "png", tmp.toFile());
            Files.move(tmp, cacheFile);
        }
        return cacheFile;
    }
}
