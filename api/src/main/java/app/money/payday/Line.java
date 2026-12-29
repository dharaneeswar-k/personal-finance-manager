package app.money.payday;

import java.time.LocalDate;

/** One thing the salary is for. ref: the bill, loan, card, fund, goal, cost or part of his own. due: only for what has a day. */
record Line(Kind kind, Long ref, String name, String icon, LocalDate due, long amount) {
    enum Kind {
        BILL, EMI, CARD, SIP, GOAL, COST, SAVE, INVEST;

        boolean mustPay() {
            return this == BILL || this == EMI || this == CARD;
        }

        /** He decides how much, and ticks it off himself. */
        boolean isHis() {
            return ordinal() >= GOAL.ordinal();
        }
    }

    /** The same payment, also when its amount has changed. */
    record Key(Kind kind, Long ref, LocalDate due) {}

    Key key() {
        return new Key(kind, ref, due);
    }
}
