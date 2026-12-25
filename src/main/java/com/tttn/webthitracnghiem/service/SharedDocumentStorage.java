package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.SharedDocument;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipFile;

@Service
public class SharedDocumentStorage {
    private static final Logger LOG = LoggerFactory.getLogger(SharedDocumentStorage.class);
    private static final Map<String, String> OFFICE_TYPES = Map.of(
            "doc", "application/msword", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "ppt", "application/vnd.ms-powerpoint", "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");

    private final Path privateRoot;
    private final Path spool;
    private final long maxBytes;
    private final int spoolGroup;

    public SharedDocumentStorage(@Value("${app.shared-documents.storage:private-data/shared-documents}") String privateRoot,
                                 @Value("${app.shared-documents.spool:private-data/document-conversion}") String spool,
                                 @Value("${app.shared-documents.max-bytes:52428800}") long maxBytes,
                                 @Value("${app.shared-documents.spool-group:-1}") int spoolGroup) {
        this.privateRoot = Path.of(privateRoot).toAbsolutePath().normalize();
        this.spool = Path.of(spool).toAbsolutePath().normalize();
        this.maxBytes = maxBytes;
        this.spoolGroup = spoolGroup;
    }

    public StoredFile store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() > maxBytes) {
            throw new IllegalArgumentException("Chọn tệp có dung lượng từ 1 byte đến " + maxMegabytes() + " MB.");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").strip();
        int dot = name.lastIndexOf('.');
        String extension = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (name.length() > 255 || !("pdf".equals(extension) || OFFICE_TYPES.containsKey(extension))) {
            throw new IllegalArgumentException("Chỉ chấp nhận tệp PDF, DOC, DOCX, PPT hoặc PPTX với tên tệp hợp lệ.");
        }
        String key = UUID.randomUUID().toString();
        Path original = original(key, extension);
        Files.createDirectories(privateRoot);
        try (var input = file.getInputStream()) {
            Files.copy(input, original);
            validate(original, extension);
            return new StoredFile(key, name, extension);
        } catch (IOException | RuntimeException failure) {
            delete(original);
            throw failure;
        }
    }

    public long maxMegabytes() { return maxBytes / (1024L * 1024L); }

    public List<DocxTextEditor.Edit> readWord(SharedDocument doc) throws IOException {
        try (var input = Files.newInputStream(original(doc.getFileKey(), doc.getExtension()))) {
            return DocxTextEditor.read(input);
        } catch (POIXMLException problem) {
            throw new IllegalArgumentException("Không thể mở tệp Word này để chỉnh sửa. Bạn có thể thay tệp.", problem);
        }
    }

    public StoredFile editWord(SharedDocument doc, List<DocxTextEditor.Edit> edits) throws IOException {
        String key = UUID.randomUUID().toString();
        Path edited = original(key, "docx");
        try {
            try (var input = Files.newInputStream(original(doc.getFileKey(), "docx"));
                 var output = Files.newOutputStream(edited)) {
                DocxTextEditor.write(input, output, edits);
            }
            if (Files.size(edited) > maxBytes) throw new IllegalArgumentException("Tệp Word đã sửa vượt quá giới hạn dung lượng.");
            validate(edited, "docx");
            return new StoredFile(key, doc.getFileName(), "docx");
        } catch (POIXMLException problem) {
            delete(edited);
            throw new IllegalArgumentException("Không thể lưu chỉnh sửa cho tệp Word này. Bạn có thể thay tệp.", problem);
        } catch (RuntimeException | IOException problem) {
            delete(edited);
            throw problem;
        }
    }

    public String mediaType(String extension) {
        return "pdf".equals(extension) ? "application/pdf" : OFFICE_TYPES.get(extension);
    }

    public Resource resource(SharedDocument doc, boolean preview) {
        return new FileSystemResource(preview && !doc.isPdf() ? preview(doc.getFileKey()) : original(doc.getFileKey(), doc.getExtension()));
    }

    public void discard(StoredFile stored) {
        discardAttachment(stored.key(), stored.extension());
    }

    public void discardAttachment(String key, String extension) {
        delete(original(key, extension));
        if (!"pdf".equals(extension)) delete(preview(key));
    }

    public ConversionResult poll(SharedDocument doc) throws IOException {
        return poll(doc.getFileKey(), doc.getExtension(), doc.getJobKey());
    }

    public ConversionResult poll(String fileKey, String extension, String jobKey) throws IOException {
        Path job = spool.resolve(jobKey);
        Path output = job.resolve("preview.pdf");
        if (Files.isRegularFile(output)) {
            validate(output, "pdf");
            Files.copy(output, preview(fileKey), StandardCopyOption.REPLACE_EXISTING);
            return ConversionResult.READY;
        }
        if (Files.isRegularFile(job.resolve("failed"))) {
            return ConversionResult.FAILED;
        }
        Path request = job.resolve("input." + extension);
        if (Files.notExists(request)) {
            Files.createDirectories(job);
            shareWithConverter(job, "rwxrwx---");
            Path staged = Files.createTempFile(job, "input-", ".tmp");
            try {
                Files.copy(original(fileKey, extension), staged, StandardCopyOption.REPLACE_EXISTING);
                shareWithConverter(staged, "rw-r-----");
                Files.move(staged, request, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                delete(staged);
            }
        }
        return ConversionResult.WAITING;
    }

    public void purgeAttachment(String fileKey, String extension, String jobKey) throws IOException {
        if (jobKey != null) {
            Path job = spool.resolve(jobKey);
            if (Files.isDirectory(job)) {
                try (var entries = Files.newDirectoryStream(job)) {
                    for (Path entry : entries) Files.deleteIfExists(entry);
                }
                Files.deleteIfExists(job);
            }
        }
        Files.deleteIfExists(original(fileKey, extension));
        if (!"pdf".equals(extension)) Files.deleteIfExists(preview(fileKey));
    }

    public void cleanJob(String key, String extension) {
        Path job = spool.resolve(key);
        delete(job.resolve("input." + extension));
        delete(job.resolve("preview.pdf"));
        delete(job.resolve("preview.part"));
        delete(job.resolve("failed"));
        delete(job);
    }

    private Path original(String fileKey, String extension) { return privateRoot.resolve(fileKey + "." + extension); }
    private Path preview(String fileKey) { return privateRoot.resolve(fileKey + "-preview.pdf"); }

    private void shareWithConverter(Path path, String mode) throws IOException {
        if (spoolGroup >= 0) {
            Files.setAttribute(path, "unix:gid", spoolGroup);
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(mode));
        }
    }

    private void validate(Path file, String extension) {
        try {
            boolean valid = switch (extension) {
                case "pdf" -> validPdf(file);
                case "doc", "ppt" -> validBinaryOffice(file, extension);
                case "docx", "pptx" -> validOpenXml(file, extension);
                default -> false;
            };
            if (valid) return;
        } catch (IOException | RuntimeException failure) {
            LOG.debug("Rejected invalid shared document", failure);
        }
        throw new IllegalArgumentException("Tệp không đúng định dạng, bị hỏng, chứa macro hoặc được khóa bằng mật khẩu.");
    }

    private boolean validPdf(Path file) throws IOException {
        try (PDDocument pdf = PDDocument.load(file.toFile(), MemoryUsageSetting.setupTempFileOnly())) {
            return !pdf.isEncrypted() && pdf.getNumberOfPages() > 0;
        }
    }

    private boolean validBinaryOffice(Path file, String extension) throws IOException {
        try (POIFSFileSystem office = new POIFSFileSystem(file.toFile(), true)) {
            var root = office.getRoot();
            return root.hasEntry("doc".equals(extension) ? "WordDocument" : "PowerPoint Document")
                    && !root.hasEntry("EncryptedPackage") && !root.hasEntry("_VBA_PROJECT_CUR") && !root.hasEntry("Macros");
        }
    }

    private boolean validOpenXml(Path file, String extension) throws IOException {
        try (ZipFile office = new ZipFile(file.toFile())) {
            return office.getEntry("[Content_Types].xml") != null
                    && office.getEntry("docx".equals(extension) ? "word/document.xml" : "ppt/presentation.xml") != null
                    && office.stream().noneMatch(entry -> entry.getName().toLowerCase(Locale.ROOT).endsWith("/vbaproject.bin"));
        }
    }

    private void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException failure) {
            LOG.warn("Could not remove shared document staging file {}", path.getFileName(), failure);
        }
    }

    public enum ConversionResult { WAITING, READY, FAILED }
    public record StoredFile(String key, String name, String extension) { }
}
