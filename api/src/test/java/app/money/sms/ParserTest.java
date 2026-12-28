package app.money.sms;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Message styles are from his real samples. Every number, name, amount and date is changed. */
public class ParserTest {
    public static final String UNION_DEBIT = "Union Bank of India A/c*1234 Dr Rs2500.50 on 08-01-27 21:27 by MB 111122223333 Fv.  R K, Bal Rs5000.25 Not U?Call 18000000/SMS BLOCK 1234 to 9000000000";
    public static final String UNION_NEFT = "Your SB A/c *1234 Credited for Rs.9000.00 on 09-01-2027 12:33:39 by NEFT/ ABC COMPANY LIMI UTR: ABCDH01234567890 Avl Bal Rs.14000.25 -Union Bank of India";
    public static final String UNION_MOBILE = "A/c *1234 Credited for Rs:500.00 on 09-01-2027 17:55:29 by Mob Bk ref no 444455556666 Avl Bal Rs:14500.25.Never Share OTP/PIN/CVV-Union Bank of India";
    public static final String ICICI_CREDIT = "ICICI Bank Savings Account XX123 is credited with Rs 1.00 on 09-Jan-27 at 23:54:32 for payment received from MR RAVI via UPI App. UPI Ref. No.: 777788889999";
    public static final String ICICI_DEBIT = "ICICI Bank Savings Account XX123 is debited for Rs 1,250.00 on 09-Jan-27 at 23:55:02 for payment to SWIGGY from UPI App. UPI Ref. No.: 222233334444. Call 18000000 for dispute.";

    /** slice sends emails. This is the text of one, up to "Best". */
    public static final String SLICE_DEBIT = "Hi Dharaneeswar,\n\n₹1,250.50 debited from your slice account xx4321 via UPI.\n\nTransaction date\n09-Jan-27\nTo\nRAVI K\nRRN\n777788889999\n";
    public static final String SLICE_CREDIT = "Hi Dharaneeswar, You have received ₹1 via UPI in your slice bank account xx4321. Avl. Bal. ₹500.92 Transaction date 09-Jan-27 From RAVI K RRN 666677778888";

    final SliceParser slice = new SliceParser();
    final UnionBankParser union = new UnionBankParser();
    final IciciParser icici = new IciciParser();

    @Test
    void unionDebit() {
        assertThat(union.parse(SmsText.tidy(UNION_DEBIT))).contains(new ParsedSms(false, 250050, "1234",
                LocalDateTime.of(2027, 1, 8, 21, 27), "R K", "111122223333", 500025L));
    }

    @Test
    void unionCredits() {
        assertThat(union.parse(SmsText.tidy(UNION_NEFT))).contains(new ParsedSms(true, 900000, "1234",
                LocalDateTime.of(2027, 1, 9, 12, 33, 39), "ABC COMPANY LIMI", "ABCDH01234567890", 1400025L));
        assertThat(union.parse(SmsText.tidy(UNION_MOBILE))).contains(new ParsedSms(true, 50000, "1234",
                LocalDateTime.of(2027, 1, 9, 17, 55, 29), null, "444455556666", 1450025L));
    }

    @Test
    void iciciBothWays() {
        assertThat(icici.parse(ICICI_CREDIT)).contains(new ParsedSms(true, 100, "123",
                LocalDateTime.of(2027, 1, 9, 23, 54, 32), "MR RAVI", "777788889999", null));
        assertThat(icici.parse(ICICI_DEBIT)).contains(new ParsedSms(false, 125000, "123",
                LocalDateTime.of(2027, 1, 9, 23, 55, 2), "SWIGGY", "222233334444", null));
    }

    @Test
    void sliceBothWays() {
        LocalDateTime noon = LocalDateTime.of(2027, 1, 9, 12, 0);
        assertThat(slice.parse(SmsText.tidy(SLICE_DEBIT))).contains(new ParsedSms(false, 125050, "4321", noon, "RAVI K", "777788889999", null));
        assertThat(slice.parse(SLICE_CREDIT)).contains(new ParsedSms(true, 100, "4321", noon, "RAVI K", "666677778888", 50092L));
        assertThat(slice.parse(SLICE_CREDIT.replace(" Avl. Bal. ₹500.92", "")).orElseThrow().balance()).isNull();
        assertThat(slice.parse(SLICE_CREDIT.replace("09-Jan-27", "39-Jan-27"))).isEmpty();
        assertThat(slice.parse(SLICE_CREDIT.replace("₹1 ", "₹ "))).isEmpty();
        assertThat(slice.parse(SmsText.tidy(SLICE_DEBIT + SLICE_CREDIT))).as("two payments in one").isEmpty();
        assertThat(slice.parse(SmsText.tidy(SLICE_DEBIT + SLICE_DEBIT))).as("two payments in one").isEmpty();
        assertThat(slice.isFrom(ICICI_CREDIT) || icici.isFrom(SLICE_CREDIT) || union.isFrom(SLICE_CREDIT)).isFalse();
    }

    @Test
    void changedCopies() {
        assertThat(union.parse(UNION_DEBIT.replaceAll(" +", " ").replace("2500.50", "1,00,000")).orElseThrow().amount()).isEqualTo(10000000);
        assertThat(union.parse(UNION_NEFT.replace(" Avl Bal Rs.14000.25", "")).orElseThrow().balance()).isNull();
        assertThat(icici.parse(SmsText.tidy(ICICI_DEBIT.replace(" ", "  \n "))).orElseThrow().amount()).isEqualTo(125000);
    }

    @Test
    void aMissingOrImpossiblePartIsNotGuessed() {
        assertThat(union.parse(UNION_NEFT.replace("Rs.9000.00", "Rs."))).isEmpty();
        assertThat(union.parse(UNION_NEFT.replace("09-01-2027", "39-01-2027"))).isEmpty();
        assertThat(icici.parse(ICICI_DEBIT.replace("XX123", ""))).isEmpty();
        assertThat(icici.parse(ICICI_DEBIT.replace("09-Jan-27", "09-Foo-27"))).isEmpty();
        assertThat(union.parse(SmsText.tidy(UNION_DEBIT + " " + UNION_NEFT))).as("two payments in one").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "123456 is your OTP for Rs 500 at SHOP. Never share OTP with anyone. -Union Bank of India",
        "Your one time password is 123456 - ICICI Bank",
        "ICICI Bank: verification code 9876",
        "Do not share OTP/PIN. OTP is 4455"
    })
    void otpMessages(String text) {
        assertThat(SmsText.hasOtp(text)).isTrue();
    }

    @Test
    void aWarningAboutOtpIsNotAnOtp() {
        assertThat(SmsText.hasOtp(UNION_MOBILE)).isFalse();
        assertThat(SmsText.hasOtp("Do not share your OTP or PIN.")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Rs 500 will be debited from your ICICI Bank account on 05-Jan-27",
        "RAVI has requested Rs 500 from you - ICICI Bank",
        "Your ICICI Bank card bill of Rs 500 is due on 5 Jan",
        "Your payment of Rs 500 failed - Union Bank of India"
    })
    void noMoneyMoved(String text) {
        assertThat(SmsText.notFinished(text)).isTrue();
        assertThat(SmsText.notFinished(UNION_DEBIT + ICICI_DEBIT + UNION_NEFT)).isFalse();
    }

    @Test
    void maskingKeepsTheAmountAndHidesThePerson() {
        String masked = SmsText.mask("ICICI Bank Acct XX123 paid Rs 250.00 on 09-Jan-27 to RAVI KUMAR ravi@upi ref 123456789012. Avl Bal Rs.5000.00 Call 9000000000");
        assertThat(masked).contains("Rs 250.00", "09-Jan-27").doesNotContain("RAVI", "KUMAR", "ravi@upi", "123", "5000", "9000");
        assertThat(SmsText.mask(UNION_DEBIT.replace("Dr", "Paid"))).contains("Rs2500.50").doesNotContain("1234", "1111", "5000", "R K");
        assertThat(SmsText.mask("ICICI Bank Acct XX123 debited for Rs 75.00 on 09-Jan-27; Ravi KUMAR credited. UPI:123456789012"))
                .isEqualTo("ICICI Bank Acct XX[no] debited for Rs 75.00 on 09-Jan-27; [name] credited. UPI:[no]");
    }

    @Test
    void slowTextDoesNotHang() {
        String nasty = "Union Bank of India A/c*1234 Dr Rs" + "1,".repeat(900);
        long start = System.nanoTime();
        union.parse(nasty);
        icici.parse("Account XX123 is debited for Rs 1 on 09-Jan-27 at 10:00:00 for payment to " + "a from ".repeat(280));
        slice.parse("₹1 debited from your slice account xx4321 via UPI. Transaction date 09-Jan-27 To " + "a RRN ".repeat(280));
        SmsText.mask("to " + "A ".repeat(990));
        SmsText.hasOtp("never share " + "OTP/".repeat(490) + "x");
        assertThat(System.nanoTime() - start).isLessThan(500_000_000L);
    }
}
