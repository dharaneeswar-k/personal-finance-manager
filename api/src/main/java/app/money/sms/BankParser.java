package app.money.sms;

import java.util.Optional;

/** One per bank. A parser reads only message styles seen in real samples and never guesses. */
public interface BankParser {
    String bankCode();

    /** Goes up when the parser changes. */
    int version();

    /** False when the bank names only the day. The parser then says noon. */
    default boolean hasTime() {
        return true;
    }

    /** Decided from the wording, because the phone may not tell us the sender. */
    boolean isFrom(String text);

    /** Empty when any required part is missing. The text already has single spaces. */
    Optional<ParsedSms> parse(String text);

    /** For the log when parse is empty: which part was not found. Fixed words only, nothing from the text. */
    default String missing(String text) {
        return "a new style of message";
    }
}
