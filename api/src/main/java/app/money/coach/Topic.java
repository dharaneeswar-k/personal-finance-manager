package app.money.coach;

/** What he can ask. The words are the button when it is not sure what he means. */
enum Topic {
    SPENT("How much did I spend this month?"), OFTEN("How often do I pay somewhere?"), BIGGEST("Where did most of my money go?"), WHY("Why did I spend more?"), AFFORD("Can I afford something?"),
    TODAY("How much can I spend today?"), LAST("Will my money last until my salary?"), BILLS("What do I have to pay next?"), WORTH("What is my net worth?"), BALANCE("How much money do I have?"),
    SAVE("Where can I save?"), SAVED("How much did I save?"), GOAL("When do I reach my goal?"), NOSALARY("What if my salary stops?"), HEALTH("How am I doing?"), EARNED("How much came in?"),
    LOAN("Which loan should I close first?"), EMI("Can I take an EMI?"), HABITS("What are my habits?"), REPEATS("What do I pay every month?"), SIP("How are my investments doing?"), GOLD("What is my gold worth?"),
    PRICES("How much do prices rise?"), PICK("Which stock should I buy?"), CARD("How much is my card bill?"), LENT("Who owes me money?"), WEEK("How was my week?"), CHALLENGE("Give me a challenge"), HELP("What can I ask?");

    final String question;

    Topic(String question) {
        this.question = question;
    }
}
