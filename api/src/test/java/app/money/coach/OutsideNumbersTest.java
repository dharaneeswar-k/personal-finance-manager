package app.money.coach;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class OutsideNumbersTest {
    private final OutsideNumbers numbers = new OutsideNumbers(null, new ObjectMapper(), null, false, "");

    /** The shape that the World Bank writes down for its free API: first the pages, then the years. */
    @Test
    void readsYearsAndLeavesOutEmptyOnes() {
        var found = numbers.read("""
                [{"page":1,"pages":7,"per_page":3,"total":65},[
                  {"indicator":{"id":"FP.CPI.TOTL.ZG"},"country":{"id":"IN","value":"India"},"date":"2025","value":null},
                  {"indicator":{"id":"FP.CPI.TOTL.ZG"},"country":{"id":"IN","value":"India"},"date":"2024","value":4.95303550973654},
                  {"indicator":{"id":"FP.CPI.TOTL.ZG"},"country":{"id":"IN","value":"India"},"date":"2023","value":999}]]""");
        assertThat(found).containsExactly(new OutsideNumbers.Rise(2024, new BigDecimal("4.9530")));
        assertThat(found.getFirst().text()).isEqualTo("5.0%");
        assertThat(found.getFirst().lost(1000_00)).as("1000 - 1000 / 1.04953").isEqualTo(47_19);
    }

    @Test
    void anErrorPageGivesNothing() {
        assertThat(numbers.read("[{\"message\":[{\"id\":\"120\",\"value\":\"Invalid value\"}]}]")).isEqualTo(List.of());
    }
}
