package app.money.rules.coach;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.rules.coach.Question.Days;
import app.money.rules.coach.Question.Kind;
import app.money.rules.coach.Question.Read;
import app.money.rules.coach.Question.Thing;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class QuestionTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 13); // a Wednesday
    private static final List<Thing> THINGS = List.of(new Thing(Kind.CATEGORY, 1L, "Food"), new Thing(Kind.CATEGORY, 2L, "Travel"), new Thing(Kind.SHOP, null, "Swiggy"), new Thing(Kind.SHOP, null, "Room rent"));
    private static final Words WORDS = new Words(Topics.read(file("coach/questions.txt")));

    static String file(String name) {
        try (InputStream in = QuestionTest.class.getClassLoader().getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Read read(String q) {
        return Question.read(q, TODAY, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 5), THINGS, WORDS.known());
    }

    private static void days(String q, String from, String to) {
        assertThat(read(q).days()).as(q).extracting(Days::from, Days::to).containsExactly(LocalDate.parse(from), LocalDate.parse(to));
    }

    @Test
    void readsDays() {
        days("spent today", "2027-01-13", "2027-01-13");
        days("spent yesterday?", "2027-01-12", "2027-01-12");
        days("how much ths week", "2027-01-11", "2027-01-13");
        days("last week", "2027-01-04", "2027-01-10");
        days("last mnth", "2026-12-01", "2026-12-31");
        days("last 30 days", "2026-12-15", "2027-01-13");
        days("past 2 weeks", "2026-12-31", "2027-01-13");
        days("in december", "2026-12-01", "2026-12-31");
        days("in janaury", "2027-01-01", "2027-01-13");
        days("since my salary", "2027-01-05", "2027-01-13");
        assertThat(read("how much did i spend").days()).isNull();
    }

    @Test
    void readsAmounts() {
        assertThat(read("can i afford 5k").amount()).isEqualTo(5_000_00);
        assertThat(read("a phone for ₹20,000").amount()).isEqualTo(20_000_00);
        assertThat(read("rs. 1.5 lakh").amount()).isEqualTo(1_50_000_00);
        assertThat(read("2 lakhs").amount()).isEqualTo(2_00_000_00);
        assertThat(read("99.50 rupees").amount()).isEqualTo(99_50);
        Read emi = read("an emi of 2500 for 12 months");
        assertThat(emi.amount()).isEqualTo(2_500_00);
        assertThat(emi.months()).isEqualTo(12);
        assertThat(read("spent in the last 30 days").amount()).as("days are not money").isNull();
    }

    @Test
    void readsNamesAlsoWithMistakes() {
        assertThat(read("how much on fod").thing().name()).isEqualTo("Food");
        assertThat(read("swigy last week").thing().name()).isEqualTo("Swiggy");
        assertThat(read("when is room rent").thing().name()).isEqualTo("Room rent");
        assertThat(read("how much did i spend").thing()).isNull();
    }

    /** Questions that are not in the examples. Made up here, so the real number for him can be lower. */
    @Test
    void understandsNewQuestions() {
        measure("coach/new-questions.txt", 10);
    }

    /** Written after the examples were finished, and never used to make them better. Keep it like that. */
    @Test
    void understandsQuestionsItWasNeverMadeFor() {
        measure("coach/fresh-questions.txt", 5);
    }

    private static void measure(String file, int oneOf) {
        List<String> wrong = new ArrayList<>();
        int all = 0;
        for (String line : file(file).lines().toList()) {
            String[] p = line.split("\\|");
            var best = WORDS.match(read(p[1]).rest()).getFirst();
            String topic = best.like() >= Topics.SURE ? best.topic() : "NONE";
            all++;
            if (!topic.equals(p[0])) wrong.add(p[1] + " -> " + topic + " (" + Math.round(best.like() * 100) + ")");
        }
        System.out.println(file + " understood: " + (all - wrong.size()) + " of " + all + ". Wrong: " + wrong);
        assertThat(wrong.size()).as(wrong.toString()).isLessThanOrEqualTo(all / oneOf);
    }
}
