package app.money.push;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/push")
class PushController {
    record Key(String key) {}
    record Device(@NotBlank @Size(max = 1000) String endpoint, @NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {}
    record Gone(@NotBlank String endpoint) {}

    private final PushService push;

    PushController(PushService push) {
        this.push = push;
    }

    @GetMapping("/key")
    Key key() {
        return new Key(push.publicKey());
    }

    @PostMapping("/on")
    void on(@Valid @RequestBody Device d) {
        push.add(d.endpoint(), d.p256dh(), d.auth());
    }

    @PostMapping("/off")
    void off(@Valid @RequestBody Gone g) {
        push.remove(g.endpoint());
    }
}
