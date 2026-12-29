package app.money.exchange;

import app.money.common.IndiaTime;
import app.money.common.Sheets;
import app.money.exchange.ImportService.Preview;
import app.money.exchange.ImportService.Saved;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Import and export. A file or a pasted note, never both. */
@RestController
@RequestMapping("/api")
class ExchangeController {
    private final ImportService imports;
    private final ExportService exports;
    private final IndiaTime time;

    ExchangeController(ImportService imports, ExportService exports, IndiaTime time) {
        this.imports = imports;
        this.exports = exports;
        this.time = time;
    }

    record Undo(@NotNull @Size(max = 5000) List<Long> ids) {}
    record Undone(int removed) {}

    @PostMapping("/import/preview")
    Preview preview(@RequestParam(required = false) MultipartFile file, @RequestParam(required = false) String text, @RequestParam(required = false) Long accountId) throws IOException {
        return imports.preview(bytes(file, text), accountId);
    }

    @PostMapping("/import/confirm")
    Saved confirm(@RequestParam(required = false) MultipartFile file, @RequestParam(required = false) String text, @RequestParam(required = false) Long accountId,
                  @RequestParam(required = false) Set<Integer> leaveOut, @RequestParam(required = false) Set<Integer> alsoTake) throws IOException {
        return imports.save(bytes(file, text), accountId, leaveOut == null ? Set.of() : leaveOut, alsoTake == null ? Set.of() : alsoTake);
    }

    @PostMapping("/import/undo")
    Undone undo(@Valid @RequestBody Undo undo) {
        return new Undone(imports.undo(undo.ids()));
    }

    private static byte[] bytes(MultipartFile file, String text) throws IOException {
        return file != null ? file.getBytes() : text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/export.csv")
    ResponseEntity<byte[]> csv() {
        return file(Sheets.toCsv(exports.rows()), "csv", "text/csv;charset=UTF-8");
    }

    @GetMapping("/export.xlsx")
    ResponseEntity<byte[]> excel() {
        return file(Sheets.toExcel("Entries", exports.rows()), "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    private ResponseEntity<byte[]> file(byte[] body, String ending, String type) {
        String name = "money-" + time.today() + "." + ending;
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString()).body(body);
    }
}
