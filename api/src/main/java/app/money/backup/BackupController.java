package app.money.backup;

import app.money.common.ApiException;
import app.money.common.IndiaTime;
import app.money.common.Keys;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** /api/backup is for him. /api/nightly-backup is for the script in his own Google account, which has its own key and gets only a locked file. */
@RestController
class BackupController {
    private static final int PER_HOUR = 12;
    private final BackupService backups;
    private final IndiaTime time;
    private final Deque<Instant> fetched = new ArrayDeque<>();

    BackupController(BackupService backups, IndiaTime time) {
        this.backups = backups;
        this.time = time;
    }

    record Password(@NotBlank(message = "Type your password.") String password) {}
    record Key(String key) {}
    record Done(@Min(1) long bytes) {}
    record PutBack(long entries) {}

    @GetMapping("/api/backup")
    BackupService.View view() {
        return backups.view();
    }

    @PostMapping("/api/backup/file")
    ResponseEntity<byte[]> file(@Valid @RequestBody Password body, HttpServletRequest request) {
        return answer(backups.byHand(body.password(), request.getRemoteAddr()));
    }

    @PostMapping("/api/backup/look")
    BackupService.Look look(@RequestParam MultipartFile file, @RequestParam String password) throws IOException {
        return backups.look(file.getBytes(), password);
    }

    @PostMapping("/api/backup/put-back")
    PutBack putBack(@RequestParam MultipartFile file, @RequestParam String password) throws IOException {
        return new PutBack(backups.putBack(file.getBytes(), password));
    }

    @PostMapping("/api/backup/nightly")
    Key nightly(@Valid @RequestBody Password body, HttpServletRequest request) {
        return new Key(backups.nightlyKey(body.password(), request.getRemoteAddr()));
    }

    @DeleteMapping("/api/backup/nightly")
    void stopNightly() {
        backups.stopNightly();
    }

    @GetMapping("/api/nightly-backup")
    ResponseEntity<byte[]> fetch(@RequestHeader(name = "Authorization", required = false) String authorization) {
        check(authorization);
        if (!allowed()) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY", "Too many backups. Wait an hour.");
        return answer(backups.nightly());
    }

    @PostMapping("/api/nightly-backup/done")
    void done(@RequestHeader(name = "Authorization", required = false) String authorization, @Valid @RequestBody Done body) {
        check(authorization);
        backups.nightlyIsSafe(body.bytes());
    }

    private void check(String authorization) {
        if (!backups.isNightlyKey(Keys.fromHeader(authorization))) throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_KEY", "This key does not work. Make a new one in Settings.");
    }

    private synchronized boolean allowed() {
        Instant now = time.now();
        while (!fetched.isEmpty() && !fetched.peekFirst().isAfter(now.minusSeconds(3600))) fetched.removeFirst();
        if (fetched.size() >= PER_HOUR) return false;
        fetched.addLast(now);
        return true;
    }

    private ResponseEntity<byte[]> answer(byte[] file) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("money-" + time.today() + ".moneybackup").build().toString()).body(file);
    }
}
