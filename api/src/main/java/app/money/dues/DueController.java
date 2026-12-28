package app.money.dues;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DueController {
    private final DueService dues;

    DueController(DueService dues) {
        this.dues = dues;
    }

    @GetMapping("/api/dues")
    DueService.Dues dues() {
        return dues.view();
    }
}
