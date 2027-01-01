package com.tttn.webthitracnghiem.quiz;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.imageio.ImageIO;
import javax.servlet.http.HttpServletRequest;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.Principal;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

@Controller
@RequestMapping("/classroom-quiz")
public class ClassroomQuizController {
    private final QuizAuthorService author;
    private final QuizPlayService play;
    private final QuizAiService ai;

    ClassroomQuizController(QuizAuthorService author, QuizPlayService play, QuizAiService ai) {
        this.author = author;
        this.play = play;
        this.ai = ai;
    }

    @GetMapping("/manage")
    public String manage() { return "classroom-quiz/manage"; }

    @GetMapping("/manage/room/{code}")
    public String host(@PathVariable String code, Model model) {
        model.addAttribute("code", code);
        return "classroom-quiz/host";
    }

    @GetMapping({"", "/"})
    public String joinPage() { return "classroom-quiz/play"; }

    @GetMapping("/room/{code}")
    public String room(@PathVariable String code, Model model) {
        model.addAttribute("code", code);
        return "classroom-quiz/play";
    }

    @GetMapping("/manage/api")
    @ResponseBody
    public Map<String, Object> dashboard(Principal principal) { return author.dashboard(principal.getName()); }

    @GetMapping("/manage/api/drafts/{id}")
    @ResponseBody
    public QuizAuthorService.Draft draft(@PathVariable int id, Principal principal) { return author.draft(principal.getName(), id); }

    @GetMapping("/manage/api/bank")
    @ResponseBody
    public QuizAuthorService.Bank bank(@RequestParam int subjectId, @RequestParam(required = false) Integer gradeId,
                                       @RequestParam(required = false) Integer classroomId, @RequestParam(defaultValue = "") String term,
                                       @RequestParam(defaultValue = "0") int page, Principal principal) {
        return author.bank(principal.getName(), subjectId, gradeId, classroomId, term, page);
    }

    @GetMapping("/manage/api/bank/{id}/image")
    public ResponseEntity<byte[]> bankImage(@PathVariable int id, @RequestParam int subjectId, Principal principal) {
        return imageResponse(author.bankImage(principal.getName(), subjectId, id));
    }

    @PostMapping("/manage/api/drafts")
    @ResponseBody
    public QuizAuthorService.Draft save(@RequestBody QuizAuthorService.DraftInput draft, Principal principal) {
        return author.save(principal.getName(), draft);
    }

    @PostMapping(value = "/manage/api/ai/source", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public QuizAiService.Source aiSource(@RequestParam int subjectId, @RequestParam int gradeId,
                                         @RequestParam MultipartFile file, Principal principal) {
        return ai.read(principal.getName(), subjectId, gradeId, file);
    }

    @PostMapping("/manage/api/ai/questions")
    @ResponseBody
    public QuizAiService.Preview aiQuestions(@RequestBody QuizAiService.Request request, Principal principal) {
        return ai.generate(principal.getName(), request);
    }

    @PostMapping("/manage/api/rounds")
    @ResponseBody
    public Map<String, String> open(@RequestBody QuizAuthorService.OpenInput options, Principal principal) {
        return Map.of("code", author.open(principal.getName(), options));
    }

    @PostMapping("/manage/api/drafts/open")
    @ResponseBody
    public Map<String, String> saveAndOpen(@RequestBody QuizAuthorService.SaveAndOpenInput options, Principal principal) {
        return Map.of("code", author.saveAndOpen(principal.getName(), options));
    }

    @GetMapping("/manage/api/rounds/{code}")
    @ResponseBody
    public QuizPlayService.Host hostState(@PathVariable String code, Principal principal) {
        return play.host(code, principal.getName());
    }

    public record Command(QuizPlayService.Action action, Integer index) { }

    @PostMapping("/manage/api/rounds/{code}")
    @ResponseBody
    public QuizPlayService.Host control(@PathVariable String code, @RequestBody Command command, Principal principal) {
        return play.control(code, principal.getName(), command.action(), command.index());
    }

    @GetMapping("/manage/api/rounds/{code}/qr")
    public ResponseEntity<byte[]> qr(@PathVariable String code, Principal principal,
                                     @RequestHeader(value = "X-Forwarded-Proto", required = false) String forwardedProto)
            throws WriterException, IOException {
        play.host(code, principal.getName());
        var linkBuilder = ServletUriComponentsBuilder.fromCurrentContextPath();
        if ("https".equalsIgnoreCase(forwardedProto) && "http".equals(linkBuilder.build().getScheme())) {
            linkBuilder.scheme("https").port(-1);
        }
        String link = linkBuilder.pathSegment("classroom-quiz", "room", code).build().toUriString();
        var matrix = new MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, 284, 284);
        var bitmap = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) bitmap.setRGB(x, y, matrix.get(x, y) ? 0xff000000 : 0xffffffff);
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(bitmap, "png", output);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore()).body(output.toByteArray());
    }

    @GetMapping("/manage/api/rounds/{code}/image/{index}")
    public ResponseEntity<byte[]> hostImage(@PathVariable String code, @PathVariable int index, Principal principal) {
        return imageResponse(play.hostImage(code, index, principal.getName()));
    }

    @GetMapping("/api/room/{code}")
    @ResponseBody
    public QuizPlayService.Entry entry(@PathVariable String code, HttpServletRequest request) {
        return play.entry(code, identity(request));
    }

    @PostMapping("/api/room/{code}/join")
    @ResponseBody
    public QuizPlayService.PlayerView enter(@PathVariable String code, @RequestBody QuizData.Guest guest, HttpServletRequest request) {
        return play.join(code, identity(request), guest);
    }

    @GetMapping("/api/room/{code}/state")
    @ResponseBody
    public QuizPlayService.PlayerView state(@PathVariable String code, HttpServletRequest request) {
        return play.state(code, identity(request));
    }

    @PostMapping("/api/room/{code}/answer")
    @ResponseBody
    public QuizPlayService.PlayerView answer(@PathVariable String code, @RequestBody QuizPlayService.Reply reply, HttpServletRequest request) {
        return play.answer(code, identity(request), reply);
    }

    public record Next(int index) { }

    @PostMapping("/api/room/{code}/next")
    @ResponseBody
    public QuizPlayService.PlayerView next(@PathVariable String code, @RequestBody Next next, HttpServletRequest request) {
        return play.advance(code, identity(request), next.index());
    }

    @GetMapping("/api/room/{code}/image/{index}")
    public ResponseEntity<byte[]> playerImage(@PathVariable String code, @PathVariable int index, HttpServletRequest request) {
        return imageResponse(play.image(code, index, identity(request)));
    }

    @ExceptionHandler(ResponseStatusException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> problem(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatus()).body(Map.of("message", error.getReason()));
    }

    private static QuizData.Identity identity(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        if (principal != null) return new QuizData.Identity(principal.getName(), null);
        var session = request.getSession();
        Object existing = session.getAttribute("classroomQuizBrowserKey");
        if (existing != null) return new QuizData.Identity(null, existing.toString());
        String key = UUID.randomUUID().toString();
        session.setAttribute("classroomQuizBrowserKey", key);
        return new QuizData.Identity(null, key);
    }

    private static ResponseEntity<byte[]> imageResponse(String value) {
        int separator = value.indexOf(',');
        String type = switch (value.substring(0, separator)) {
            case "data:image/png;base64" -> "image/png";
            case "data:image/jpeg;base64" -> "image/jpeg";
            case "data:image/svg+xml;base64" -> "image/svg+xml";
            default -> throw QuizData.missing("Không tìm thấy hình.");
        };
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(type))
                .body(Base64.getDecoder().decode(value.substring(separator + 1)));
    }
}
