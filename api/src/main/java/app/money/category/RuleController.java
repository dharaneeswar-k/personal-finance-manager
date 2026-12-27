package app.money.category;

import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rules")
class RuleController {
    private final MerchantRules rules;

    RuleController(MerchantRules rules) {
        this.rules = rules;
    }

    @GetMapping
    List<MerchantRules.Rule> list() {
        return rules.his();
    }

    @DeleteMapping("/{id}")
    void remove(@PathVariable long id) {
        rules.remove(id);
    }
}
