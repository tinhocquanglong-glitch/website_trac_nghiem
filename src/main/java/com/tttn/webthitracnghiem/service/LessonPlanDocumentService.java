package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.LessonPlan;
import com.tttn.webthitracnghiem.model.LessonPlanChapter;
import com.tttn.webthitracnghiem.model.LessonPlanChapterRequest;
import com.tttn.webthitracnghiem.model.LessonPlanLesson;
import com.tttn.webthitracnghiem.model.LessonPlanLessonRequest;
import com.tttn.webthitracnghiem.model.LessonPlanRequest;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.usermodel.CharacterRun;
import org.apache.poi.hwpf.usermodel.Paragraph;
import org.apache.poi.hwpf.usermodel.Range;
import org.apache.poi.xwpf.usermodel.UnderlinePatterns;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class LessonPlanDocumentService {
    public static final String FULL_STRUCTURE = "FULL_STRUCTURE";
    public static final String LESSON_CONTENT = "LESSON_CONTENT";
    private static final long MAX_FILE_SIZE = 30L * 1024L * 1024L; // 30 MB to accommodate illustrated lesson plans

    private final LessonPlanImageStorageService imageStorageService;

    public LessonPlanDocumentService() {
        this(new LessonPlanImageStorageService());
    }

    @Autowired
    public LessonPlanDocumentService(LessonPlanImageStorageService imageStorageService) {
        this.imageStorageService = imageStorageService != null ? imageStorageService : new LessonPlanImageStorageService();
    }

    public void importInto(LessonPlanRequest request) {
        MultipartFile file = request.getDocumentFile();
        if (file == null || file.isEmpty()) return;
        validate(file);
        try {
            List<DocumentBlock> blocks = read(file);
            if (FULL_STRUCTURE.equals(request.getDocumentImportMode())) {
                request.setChapters(toStructure(blocks));
            } else {
                writeLessonContent(request, blocks);
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Khong the doc noi dung file Word");
        }
    }

    public String extractPlainText(byte[] data, String filename) {
        if (data == null || data.length == 0) return "";
        String lowerName = filename == null ? "" : filename.toLowerCase(java.util.Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        try (java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(data)) {
            if (lowerName.endsWith(".doc") && !lowerName.endsWith(".docx")) {
                try (HWPFDocument doc = new HWPFDocument(bais)) {
                    Range range = doc.getRange();
                    for (int i = 0; i < range.numParagraphs(); i++) {
                        String line = range.getParagraph(i).text();
                        if (line != null && !line.isBlank()) {
                            sb.append(line.trim()).append('\n');
                        }
                    }
                }
            } else {
                try (XWPFDocument doc = new XWPFDocument(bais)) {
                    for (var bodyElement : doc.getBodyElements()) {
                        if (bodyElement instanceof XWPFParagraph p) {
                            String line = p.getText();
                            if (line != null && !line.isBlank()) {
                                sb.append(line.trim()).append('\n');
                            }
                        } else if (bodyElement instanceof XWPFTable table) {
                            for (var row : table.getRows()) {
                                StringBuilder rowText = new StringBuilder();
                                for (var cell : row.getTableCells()) {
                                    String cellTxt = cell.getText();
                                    if (cellTxt != null && !cellTxt.isBlank()) {
                                        if (rowText.length() > 0) rowText.append(" | ");
                                        rowText.append(cellTxt.trim());
                                    }
                                }
                                if (rowText.length() > 0) {
                                    sb.append(rowText).append('\n');
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ex) {
            return "";
        }
        return sb.toString().trim();
    }

    public byte[] export(LessonPlan plan) {
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XWPFParagraph title = document.createParagraph();
            XWPFRun titleRun = title.createRun();
            titleRun.setBold(true);
            titleRun.setFontSize(18);
            titleRun.setText(plan.getName() == null ? "Giao an" : plan.getName());

            XWPFParagraph scope = document.createParagraph();
            scope.createRun().setText(scopeText(plan));
            for (LessonPlanChapter chapter : plan.getPlanChapters()) {
                XWPFParagraph chapterParagraph = document.createParagraph();
                XWPFRun chapterRun = chapterParagraph.createRun();
                chapterRun.setBold(true);
                chapterRun.setFontSize(14);
                chapterRun.setText(chapter.getName());
                for (LessonPlanLesson lesson : chapter.getLessons()) {
                    XWPFParagraph lessonParagraph = document.createParagraph();
                    XWPFRun lessonRun = lessonParagraph.createRun();
                    lessonRun.setBold(true);
                    lessonRun.setFontSize(12);
                    lessonRun.setText(lesson.getName());
                    if (lesson.getPeriods() != null) {
                        document.createParagraph().createRun().setText("Thời gian thực hiện: " + lesson.getPeriods() + " tiết");
                    }
                    if (lesson.getObjectives() != null) {
                        XWPFRun objectivesTitle = document.createParagraph().createRun();
                        objectivesTitle.setBold(true);
                        objectivesTitle.setText("Mục tiêu");
                        for (String line : lesson.getObjectives().split("\n")) {
                            document.createParagraph().createRun().setText(line);
                        }
                    }
                    writeHtml(document, lesson.getContent());
                }
            }
            document.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Khong the tao file Word");
        }
    }

    private List<DocumentBlock> read(MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (filename.endsWith(".docx")) return readDocx(file.getInputStream());
        return readDoc(file.getInputStream());
    }

    private List<DocumentBlock> readDocx(InputStream input) throws IOException {
        List<DocumentBlock> blocks = new ArrayList<>();
        try (XWPFDocument document = new XWPFDocument(input)) {
            for (var bodyElement : document.getBodyElements()) {
                if (bodyElement instanceof XWPFParagraph paragraph) {
                    addParagraphBlock(blocks, document, paragraph);
                } else if (bodyElement instanceof XWPFTable table) {
                    // Table cells are content (lesson plan activity tables), never headings.
                    table.getRows().forEach(row -> row.getTableCells().forEach(cell ->
                            cell.getParagraphs().forEach(paragraph -> addParagraphBlock(blocks, null, paragraph))));
                }
            }
        }
        return blocks;
    }

    private void addParagraphBlock(List<DocumentBlock> blocks, XWPFDocument document, XWPFParagraph paragraph) {
        String text = paragraph.getText() == null ? "" : paragraph.getText().trim();
        boolean hasPics = hasPictures(paragraph);
        if (!text.isEmpty() || hasPics) {
            String styleName = null;
            if (document != null && paragraph.getStyleID() != null && document.getStyles() != null
                    && document.getStyles().getStyle(paragraph.getStyleID()) != null) {
                styleName = document.getStyles().getStyle(paragraph.getStyleID()).getName();
            }
            boolean allBold = paragraph.getRuns().stream()
                    .filter(run -> run.text() != null && !run.text().isBlank())
                    .allMatch(XWPFRun::isBold);
            blocks.add(new DocumentBlock(text, renderRuns(paragraph.getRuns()),
                    maxFontSize(paragraph.getRuns()), headingLevel(styleName != null ? styleName : paragraph.getStyleID()),
                    emphasized(text, allBold)));
        }
    }

    private boolean hasPictures(XWPFParagraph paragraph) {
        if (paragraph == null || paragraph.getRuns() == null) return false;
        for (XWPFRun run : paragraph.getRuns()) {
            List<org.apache.poi.xwpf.usermodel.XWPFPicture> pics = run.getEmbeddedPictures();
            if (pics != null && !pics.isEmpty()) return true;
        }
        return false;
    }

    private List<DocumentBlock> readDoc(InputStream input) throws IOException {
        List<DocumentBlock> blocks = new ArrayList<>();
        try (HWPFDocument document = new HWPFDocument(input)) {
            Range range = document.getRange();
            for (int i = 0; i < range.numParagraphs(); i++) {
                Paragraph paragraph = range.getParagraph(i);
                String text = paragraph.text() == null ? "" : paragraph.text().trim();
                boolean hasPics = hasPictures(paragraph, document);
                if (!text.isEmpty() || hasPics) {
                    String styleName = null;
                    var style = document.getStyleSheet().getStyleDescription(paragraph.getStyleIndex());
                    if (style != null && !paragraph.isInTable()) {
                        styleName = style.getName();
                    }
                    boolean allBold = true;
                    for (int r = 0; r < paragraph.numCharacterRuns(); r++) {
                        CharacterRun run = paragraph.getCharacterRun(r);
                        if (run.text() != null && !run.text().isBlank() && !run.isBold()) allBold = false;
                    }
                    blocks.add(new DocumentBlock(text, renderRuns(paragraph, range, document),
                            maxFontSize(paragraph, range), headingLevel(styleName), emphasized(text, allBold)));
                }
            }
        }
        return blocks;
    }

    private boolean hasPictures(Paragraph paragraph, HWPFDocument document) {
        if (paragraph == null || document == null || document.getPicturesTable() == null) return false;
        for (int i = 0; i < paragraph.numCharacterRuns(); i++) {
            if (document.getPicturesTable().hasPicture(paragraph.getCharacterRun(i))) return true;
        }
        return false;
    }

    /** 1 for title/heading 1 styles, 2 for heading 2, otherwise 0. */
    private static int headingLevel(String styleName) {
        if (styleName == null) return 0;
        String name = styleName.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        if (name.equals("title") || name.equals("heading1")) return 1;
        if (name.equals("heading2")) return 2;
        return 0;
    }

    private String renderRuns(List<XWPFRun> runs) {
        StringBuilder html = new StringBuilder("<p>");
        for (XWPFRun run : runs) {
            // Extract embedded pictures from run
            List<org.apache.poi.xwpf.usermodel.XWPFPicture> pictures = run.getEmbeddedPictures();
            if (pictures != null && !pictures.isEmpty()) {
                for (var pic : pictures) {
                    var picData = pic.getPictureData();
                    if (picData != null && picData.getData() != null && picData.getData().length > 0) {
                        try {
                            String ext = picData.suggestFileExtension();
                            String url = imageStorageService.storeImage(picData.getData(), ext, picData.getFileName());
                            if (url != null) {
                                html.append("<img src=\"").append(url)
                                        .append("\" class=\"img-fluid lesson-plan-img\" alt=\"Hình ảnh bài dạy\" style=\"max-width: 100%; height: auto; margin: 8px 0; border-radius: 4px;\">");
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }

            String text = run.text();
            if (text == null || text.isEmpty()) continue;
            html.append(formatText(text, run.isBold(), run.isItalic(),
                    run.getUnderline() != UnderlinePatterns.NONE, fontSize(run)));
        }
        return html.append("</p>").toString();
    }

    private String renderRuns(Paragraph paragraph, Range range, HWPFDocument document) {
        StringBuilder html = new StringBuilder("<p>");
        for (int i = 0; i < paragraph.numCharacterRuns(); i++) {
            CharacterRun run = paragraph.getCharacterRun(i);
            if (document != null && document.getPicturesTable() != null && document.getPicturesTable().hasPicture(run)) {
                try {
                    org.apache.poi.hwpf.usermodel.Picture pic = document.getPicturesTable().extractPicture(run, true);
                    if (pic != null && pic.getContent() != null && pic.getContent().length > 0) {
                        String ext = pic.suggestFileExtension();
                        String url = imageStorageService.storeImage(pic.getContent(), ext, "pic." + ext);
                        if (url != null) {
                            html.append("<img src=\"").append(url)
                                    .append("\" class=\"img-fluid lesson-plan-img\" alt=\"Hình ảnh bài dạy\" style=\"max-width: 100%; height: auto; margin: 8px 0; border-radius: 4px;\">");
                        }
                    }
                } catch (Exception ignored) {
                }
            }

            String text = run.text();
            if (text == null || text.isEmpty()) continue;
            html.append(formatText(text, run.isBold(), run.isItalic(),
                    run.getUnderlineCode() != 0, run.getFontSize() / 2));
        }
        return html.append("</p>").toString();
    }

    private String formatText(String text, boolean bold, boolean italic, boolean underline, int fontSize) {
        String value = escapeHtml(text).replace("\r", "").replace("\n", "<br>");
        if (fontSize > 0) value = "<font size=\"" + fontSize + "\">" + value + "</font>";
        if (underline) value = "<u>" + value + "</u>";
        if (italic) value = "<em>" + value + "</em>";
        if (bold) value = "<strong>" + value + "</strong>";
        return value;
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private int maxFontSize(List<XWPFRun> runs) {
        return runs.stream().mapToInt(this::fontSize).filter(size -> size > 0).max().orElse(0);
    }

    private int fontSize(XWPFRun run) {
        if (run.getCTR().isSetRPr() && run.getCTR().getRPr().sizeOfSzArray() > 0
                && run.getCTR().getRPr().getSzArray(0).getVal() != null) {
            Object rawSize = run.getCTR().getRPr().getSzArray(0).getVal();
            return Math.max(0, Integer.parseInt(rawSize.toString()) / 2);
        }
        return 0;
    }

    private int maxFontSize(Paragraph paragraph, Range range) {
        int max = 0;
        for (int i = 0; i < paragraph.numCharacterRuns(); i++) {
            CharacterRun run = paragraph.getCharacterRun(i);
            max = Math.max(max, run.getFontSize() / 2);
        }
        return max;
    }

    private static final Pattern TOPIC_LINE = Pattern.compile("^(phan|chu de|chuyen de|chuong)\\s*([0-9]+|[ivxlc]+)\\b.*");
    private static final Pattern LESSON_LINE = Pattern.compile("^bai\\s*[0-9]+\\b.*");
    private static final Pattern PERIOD_LINE = Pattern.compile("^tiet\\s*[0-9]+\\b.*");
    private static final Pattern OBJECTIVES_LINE = Pattern.compile("^(i\\s*[.:)\\-]\\s*)?muc tieu\\b.*");
    private static final Pattern NEXT_SECTION_LINE = Pattern.compile("^(ii|iii|iv|v|vi)\\s*[.:)\\-].*");
    private static final Pattern PERIODS_COUNT = Pattern.compile("thoi gian( thuc hien)?\\s*:?\\s*([0-9]+)\\s*tiet");
    private static final int MAX_HEADING_LENGTH = 150;

    /**
     * Splits a lesson-plan document into topics and lessons. Signals, strongest first:
     * Word heading styles, then numbered lines ("Chủ đề 1", "Chương II", "Bài 3"; "Tiết 5"
     * only when the file has no "Bài" lines), then the old font-size heuristic as a fallback.
     * Each lesson also gets its objectives ("I. Mục tiêu" section) and period count when present.
     */
    private List<LessonPlanChapterRequest> toStructure(List<DocumentBlock> blocks) {
        int baseLevel = blocks.stream().mapToInt(DocumentBlock::headingLevel).filter(l -> l > 0).min().orElse(0);
        boolean hasHeadingStyles = baseLevel > 0;
        boolean hasLessons = blocks.stream().anyMatch(b -> matches(b.text(), LESSON_LINE));
        boolean hasTopics = blocks.stream().anyMatch(b -> matches(b.text(), TOPIC_LINE));

        List<LessonPlanChapterRequest> chapters = new ArrayList<>();
        LessonPlanChapterRequest currentChapter = null;
        LessonPlanLessonRequest currentLesson = null;
        StringBuilder currentLessonContent = new StringBuilder();

        for (int i = 0; i < blocks.size(); i++) {
            DocumentBlock block = blocks.get(i);
            String text = block.text();
            boolean isTopic = isTopicHeading(block, baseLevel, hasHeadingStyles, hasTopics);
            boolean isLesson = !isTopic && isLessonHeading(block, baseLevel, hasHeadingStyles, hasLessons);

            if (isTopic) {
                flushContent(currentLesson, currentLessonContent);
                currentLesson = null;
                currentChapter = new LessonPlanChapterRequest();
                currentChapter.setName(text);
                chapters.add(currentChapter);
            } else if (isLesson) {
                flushContent(currentLesson, currentLessonContent);
                if (currentChapter == null) {
                    currentChapter = new LessonPlanChapterRequest();
                    currentChapter.setName("Chủ đề chung");
                    chapters.add(currentChapter);
                }
                currentLesson = new LessonPlanLessonRequest();
                currentLesson.setName(text);
                currentChapter.getLessons().add(currentLesson);
                currentLesson.setObjectives(extractObjectives(blocks, i + 1));
                currentLesson.setPeriods(extractPeriods(blocks, i + 1));
            } else if (currentLesson != null) {
                currentLessonContent.append(block.html());
            } else if (currentChapter != null) {
                currentLesson = new LessonPlanLessonRequest();
                currentLesson.setName("Nội dung mở đầu");
                currentChapter.getLessons().add(currentLesson);
                currentLessonContent.append(block.html());
            }
        }
        flushContent(currentLesson, currentLessonContent);

        if (chapters.isEmpty() && !blocks.isEmpty()) {
            LessonPlanChapterRequest fallbackChapter = new LessonPlanChapterRequest();
            fallbackChapter.setName(blocks.get(0).text().isBlank() ? "Chủ đề 1" : blocks.get(0).text());
            LessonPlanLessonRequest fallbackLesson = new LessonPlanLessonRequest();
            fallbackLesson.setName("Bài 1");
            StringBuilder all = new StringBuilder();
            for (DocumentBlock b : blocks) all.append(b.html());
            fallbackLesson.setContent(all.toString());
            fallbackChapter.getLessons().add(fallbackLesson);
            chapters.add(fallbackChapter);
        }
        return chapters;
    }

    private boolean isTopicHeading(DocumentBlock block, int baseLevel, boolean hasHeadingStyles, boolean hasTopics) {
        if (block.text().length() > MAX_HEADING_LENGTH) return false;
        if (hasHeadingStyles && block.headingLevel() == baseLevel) return true;
        if (matches(block.text(), TOPIC_LINE)) return true;
        return !hasHeadingStyles && !hasTopics && block.emphasized() && block.fontSize() >= 16;
    }

    private boolean isLessonHeading(DocumentBlock block, int baseLevel, boolean hasHeadingStyles, boolean hasLessons) {
        if (block.text().length() > MAX_HEADING_LENGTH) return false;
        if (hasHeadingStyles && block.headingLevel() == baseLevel + 1) return true;
        if (matches(block.text(), LESSON_LINE)) return true;
        if (!hasLessons && matches(block.text(), PERIOD_LINE)) return true;
        return !hasHeadingStyles && block.emphasized() && block.fontSize() >= 13 && block.fontSize() < 16;
    }

    private static boolean matches(String text, Pattern pattern) {
        String ascii = stripAccents(text).toLowerCase(java.util.Locale.ROOT).trim();
        return pattern.matcher(ascii).matches();
    }

    private static String stripAccents(String value) {
        if (value == null) return "";
        String normalized = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'D');
    }

    private String extractObjectives(List<DocumentBlock> blocks, int startIndex) {
        StringBuilder objectives = new StringBuilder();
        boolean inside = false;
        int max = Math.min(blocks.size(), startIndex + 12);
        for (int i = startIndex; i < max; i++) {
            String text = blocks.get(i).text();
            if (matches(text, OBJECTIVES_LINE)) {
                inside = true;
                continue;
            }
            if (inside) {
                if (matches(text, NEXT_SECTION_LINE) || isHeading(blocks.get(i))) break;
                if (!text.isBlank()) {
                    if (objectives.length() > 0) objectives.append('\n');
                    objectives.append(text);
                }
            }
        }
        return objectives.length() == 0 ? null : objectives.toString();
    }

    private Integer extractPeriods(List<DocumentBlock> blocks, int startIndex) {
        int max = Math.min(blocks.size(), startIndex + 6);
        for (int i = startIndex; i < max; i++) {
            String ascii = stripAccents(blocks.get(i).text()).toLowerCase(java.util.Locale.ROOT);
            Matcher matcher = PERIODS_COUNT.matcher(ascii);
            if (matcher.find()) {
                try {
                    return Integer.parseInt(matcher.group(2));
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private boolean isHeading(DocumentBlock block) {
        return block.headingLevel() > 0 || block.fontSize() >= 13;
    }

    private void writeLessonContent(LessonPlanRequest request, List<DocumentBlock> blocks) {
        if (request.getChapters() == null || request.getChapters().isEmpty()) return;
        List<LessonPlanLessonRequest> targetLessons = new ArrayList<>();
        for (LessonPlanChapterRequest chapter : request.getChapters()) {
            if (chapter.getLessons() != null) targetLessons.addAll(chapter.getLessons());
        }
        if (targetLessons.isEmpty()) return;

        if (targetLessons.size() == 1) {
            StringBuilder all = new StringBuilder();
            for (DocumentBlock block : blocks) all.append(block.html());
            targetLessons.get(0).setContent(all.toString());
            return;
        }

        int[] boundaries = new int[targetLessons.size()];
        int cursor = 0;
        for (int b = 0; b < blocks.size() && cursor < targetLessons.size(); b++) {
            if (matchesLesson(blocks.get(b).text(), targetLessons.get(cursor).getName())) {
                boundaries[cursor++] = b;
            }
        }

        if (cursor == 0) {
            int perLesson = Math.max(1, blocks.size() / targetLessons.size());
            for (int i = 0; i < targetLessons.size(); i++) {
                int start = i * perLesson;
                int end = (i == targetLessons.size() - 1) ? blocks.size() : Math.min(blocks.size(), (i + 1) * perLesson);
                targetLessons.get(i).setContent(sliceHtml(blocks, start, end));
            }
            return;
        }

        for (int i = 0; i < cursor; i++) {
            int start = boundaries[i];
            int end = (i + 1 < cursor) ? boundaries[i + 1] : (cursor == targetLessons.size() ? blocks.size() : boundaries[i] + 1);
            targetLessons.get(i).setContent(sliceHtml(blocks, start, end));
        }
        for (int i = cursor; i < targetLessons.size(); i++) {
            targetLessons.get(i).setContent(sliceHtml(blocks, boundaries[cursor - 1], blocks.size()));
        }
    }

    private boolean matchesLesson(String blockText, String lessonName) {
        if (blockText == null || lessonName == null) return false;
        String b = stripAccents(blockText).toLowerCase(java.util.Locale.ROOT).trim();
        String l = stripAccents(lessonName).toLowerCase(java.util.Locale.ROOT).trim();
        if (b.equals(l)) return true;
        Matcher mb = Pattern.compile("^(bai|tiet)\\s*([0-9]+)\\b").matcher(b);
        Matcher ml = Pattern.compile("^(bai|tiet)\\s*([0-9]+)\\b").matcher(l);
        return mb.find() && ml.find() && mb.group(2).equals(ml.group(2));
    }

    private String sliceHtml(List<DocumentBlock> blocks, int start, int end) {
        StringBuilder result = new StringBuilder();
        for (int i = start; i < end && i < blocks.size(); i++) result.append(blocks.get(i).html());
        for (int i = start; i < blocks.size(); i++) result.append(blocks.get(i).html());
        return result.toString();
    }

    private void flushContent(LessonPlanLessonRequest lesson, StringBuilder content) {
        if (lesson != null && content.length() > 0) lesson.setContent(content.toString());
        content.setLength(0);
    }

    private void writeHtml(XWPFDocument document, String html) throws IOException {
        if (html == null || html.trim().isEmpty()) {
            document.createParagraph();
            return;
        }
        new ParserDelegator().parse(new StringReader(html), new WordHtmlCallback(document, imageStorageService), true);
    }

    private String scopeText(LessonPlan plan) {
        String subject = plan.getSubject() == null ? "" : plan.getSubject().getName();
        String grade = plan.getGrade() == null ? "" : plan.getGrade().getDisplayName();
        return (subject + " - " + grade).trim();
    }

    private void validate(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!(filename.endsWith(".doc") || filename.endsWith(".docx"))) {
            throw new IllegalArgumentException("Chi chap nhan file Word .doc hoac .docx");
        }
        if (file.getSize() > MAX_FILE_SIZE) throw new IllegalArgumentException("File Word khong duoc lon hon 30 MB");
    }

    /** One paragraph; emphasized = all bold or all upper case, as lesson titles usually are. */
    private record DocumentBlock(String text, String html, int fontSize, int headingLevel, boolean emphasized) {
    }

    private static boolean emphasized(String text, boolean allBold) {
        return allBold || (text.chars().anyMatch(Character::isLetter)
                && text.equals(text.toUpperCase(java.util.Locale.forLanguageTag("vi"))));
    }

    private static final class WordHtmlCallback extends HTMLEditorKit.ParserCallback {
        private final XWPFDocument document;
        private final LessonPlanImageStorageService imageStorageService;
        private XWPFParagraph paragraph;
        private boolean bold;
        private boolean italic;
        private boolean underline;
        private boolean subscript;
        private boolean superscript;
        private int fontSize;
        private int listDepth;
        private boolean orderedList;
        private int listItemNumber;

        private WordHtmlCallback(XWPFDocument document, LessonPlanImageStorageService imageStorageService) {
            this.document = document;
            this.imageStorageService = imageStorageService;
        }

        @Override
        public void handleStartTag(HTML.Tag tag, MutableAttributeSet attributes, int position) {
            if (tag == HTML.Tag.P || tag == HTML.Tag.DIV) finishParagraph();
            if (tag == HTML.Tag.P || tag == HTML.Tag.DIV || tag == HTML.Tag.LI) ensureParagraph();
            if (tag == HTML.Tag.IMG) {
                handleImg(attributes);
                return;
            }
            if (tag == HTML.Tag.LI) {
                addPlainText(orderedList ? (listItemNumber++) + ". " : "- ");
            } else if (tag == HTML.Tag.UL || tag == HTML.Tag.OL) {
                listDepth++;
                orderedList = tag == HTML.Tag.OL;
                listItemNumber = 1;
            } else if (tag == HTML.Tag.STRONG || tag == HTML.Tag.B) {
                bold = true;
            } else if (tag == HTML.Tag.EM || tag == HTML.Tag.I) {
                italic = true;
            } else if (tag == HTML.Tag.U) {
                underline = true;
            } else if (tag == HTML.Tag.SUB) {
                subscript = true;
            } else if (tag == HTML.Tag.SUP) {
                superscript = true;
            } else if (tag == HTML.Tag.FONT) {
                fontSize = parseSize(attributes.getAttribute(HTML.Attribute.SIZE));
            }
        }

        @Override
        public void handleEndTag(HTML.Tag tag, int position) {
            if (tag == HTML.Tag.STRONG || tag == HTML.Tag.B) bold = false;
            if (tag == HTML.Tag.EM || tag == HTML.Tag.I) italic = false;
            if (tag == HTML.Tag.U) underline = false;
            if (tag == HTML.Tag.SUB) subscript = false;
            if (tag == HTML.Tag.SUP) superscript = false;
            if (tag == HTML.Tag.FONT) fontSize = 0;
            if (tag == HTML.Tag.P || tag == HTML.Tag.DIV || tag == HTML.Tag.LI) finishParagraph();
            if (tag == HTML.Tag.UL || tag == HTML.Tag.OL) listDepth = Math.max(0, listDepth - 1);
        }

        @Override
        public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet attributes, int position) {
            if (tag == HTML.Tag.BR) {
                ensureParagraph().createRun().addBreak();
            } else if (tag == HTML.Tag.IMG) {
                handleImg(attributes);
            }
        }

        private void handleImg(MutableAttributeSet attributes) {
            if (attributes == null || imageStorageService == null) return;
            Object srcObj = attributes.getAttribute(HTML.Attribute.SRC);
            if (srcObj == null) return;
            String src = srcObj.toString();
            try {
                byte[] data = imageStorageService.loadImage(src);
                if (data != null && data.length > 0) {
                    finishParagraph();
                    XWPFParagraph imgPara = document.createParagraph();
                    imgPara.setAlignment(org.apache.poi.xwpf.usermodel.ParagraphAlignment.CENTER);
                    XWPFRun run = imgPara.createRun();
                    int picType = determinePictureType(src, data);
                    int[] dims = computeDimensions(data);
                    run.addPicture(new java.io.ByteArrayInputStream(data), picType, "image",
                            org.apache.poi.util.Units.toEMU(dims[0]),
                            org.apache.poi.util.Units.toEMU(dims[1]));
                }
            } catch (Exception ignored) {
            }
        }

        private static int determinePictureType(String src, byte[] data) {
            String lower = src.toLowerCase(java.util.Locale.ROOT);
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.contains("image/jpeg")) {
                return XWPFDocument.PICTURE_TYPE_JPEG;
            }
            if (lower.endsWith(".gif") || lower.contains("image/gif")) {
                return XWPFDocument.PICTURE_TYPE_GIF;
            }
            if (data != null && data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) {
                return XWPFDocument.PICTURE_TYPE_JPEG;
            }
            return XWPFDocument.PICTURE_TYPE_PNG;
        }

        private static int[] computeDimensions(byte[] data) {
            int width = 400;
            int height = 300;
            try {
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
                if (img != null) {
                    width = img.getWidth();
                    height = img.getHeight();
                }
            } catch (Exception ignored) {
            }
            double maxWidth = 450.0;
            if (width > maxWidth) {
                double scale = maxWidth / width;
                width = (int) maxWidth;
                height = Math.max(30, (int) (height * scale));
            }
            return new int[]{width, height};
        }

        @Override
        public void handleText(char[] data, int position) {
            if (data.length == 0) return;
            ensureParagraph();
            XWPFRun run = paragraph.createRun();
            run.setBold(bold);
            run.setItalic(italic);
            if (underline) run.setUnderline(UnderlinePatterns.SINGLE);
            if (fontSize > 0) run.setFontSize(fontSize);
            if (subscript) run.setSubscript(org.apache.poi.xwpf.usermodel.VerticalAlign.SUBSCRIPT);
            if (superscript) run.setSubscript(org.apache.poi.xwpf.usermodel.VerticalAlign.SUPERSCRIPT);
            run.setText(new String(data));
        }

        private XWPFParagraph ensureParagraph() {
            if (paragraph == null) paragraph = document.createParagraph();
            return paragraph;
        }

        private void finishParagraph() {
            paragraph = null;
        }

        private void addPlainText(String text) {
            ensureParagraph().createRun().setText(text);
        }

        private int parseSize(Object value) {
            if (value == null) return 0;
            try {
                return Integer.parseInt(value.toString());
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
    }
}
