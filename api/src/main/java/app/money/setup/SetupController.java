package app.money.setup;

import app.money.setup.SetupService.State;
import app.money.setup.SetupService.Step;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/setup")
class SetupController {
    private final SetupService setup;

    SetupController(SetupService setup) {
        this.setup = setup;
    }

    @GetMapping
    List<State> steps() {
        return setup.steps();
    }

    @PostMapping("/{step}/skip")
    List<State> skip(@PathVariable Step step) {
        setup.skip(step);
        return setup.steps();
    }

    @DeleteMapping("/{step}/skip")
    List<State> bringBack(@PathVariable Step step) {
        setup.bringBack(step);
        return setup.steps();
    }
}
