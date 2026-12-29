package app.money.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import app.money.common.Sheets;
import app.money.rules.TxnType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The layouts here are made up. They are not any bank's real statement. */
class SheetRowsTest {
    private static List<SheetRows.Row> read(String csv) {
        return SheetRows.read(Sheets.csv(csv)).orElseThrow();
    }

    @Test
    void amountsAreExactPaise() {
        assertThat(SheetRows.paise("₹1,00,000.50")).isEqualTo(10000050);
        assertThat(SheetRows.paise("Rs. 15")).isEqualTo(1500);
        assertThat(SheetRows.paise("-250.5")).isEqualTo(-25050);
        assertThat(SheetRows.paise("(250.00)")).isEqualTo(-25000);
        assertThat(SheetRows.paise("90.07 Dr")).isEqualTo(9007);
        assertThat(SheetRows.paise("12.345")).isNull();
        assertThat(SheetRows.paise("abc")).isNull();
        assertThat(SheetRows.paise("")).isNull();
    }

    @Test
    void datesAreDayFirst() {
        LocalDate day = LocalDate.of(2027, 1, 5);
        for (String text : List.of("05/01/2027", "5-1-2027", "05-01-27", "5 Jan 2027", "05-JAN-2027", "2027-01-05", "05/01/2027 14:20", "2027-01-05T00:00", "5 January 2027")) {
            assertThat(SheetRows.date(text)).as(text).isEqualTo(day);
        }
        assertThat(SheetRows.date("31/02/2027")).isNull();
        assertThat(SheetRows.date("01/13/2027")).as("month first is not guessed").isNull();
    }

    @Test
    void aStatementWithLinesAboveAndTotalsBelow() {
        var rows = read("""
                Statement of account,,,,
                Name,Someone,,,
                Txn Date,Narration,Ref No.,Withdrawal Amount (INR),Deposit Amount (INR),Balance
                01/01/2027,Opening balance,,,,1000.00
                02/01/2027,"SHOP, ONE",700100200301,250.00,,750.00
                03/01/2027,SALARY,700100200302,0.00,"40,000.00",40750.00
                """);
        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst()).returns(25000L, SheetRows.Row::amount).returns(false, SheetRows.Row::moneyIn).returns("SHOP, ONE", SheetRows.Row::shop);
        assertThat(rows.getLast()).returns(4000000L, SheetRows.Row::amount).returns(true, SheetRows.Row::moneyIn);
    }

    @Test
    void hisOwnSheet() {
        var rows = read("Date;Amount;Category;Account;Note\n1/1/2027;15;Food;Cash;Tea\n1/1/2027;oops;Food;Cash;\n;20;Food;Cash;no day\n");
        assertThat(rows).extracting(SheetRows.Row::problem).containsExactly(null, "I could not read the amount", "There is no date");
        assertThat(rows.getFirst().moneyIn()).isFalse();
        assertThat(read("Date,Amount\n1/1/2027,-15\n2/1/2027,500\n")).extracting(SheetRows.Row::moneyIn).containsExactly(false, true);
        assertThat(SheetRows.read(Sheets.csv("hello\nworld"))).isEmpty();
    }

    @Test
    void excelAndCsvGiveBackTheSameCells() {
        List<List<Object>> rows = List.of(List.of("Date", "Time", "Type", "Amount", "Note"),
                List.of(LocalDate.of(2027, 1, 5), "09:15", "Income", BigDecimal.valueOf(25009, 2), "=HYPERLINK(\"x\"), தேநீர்\nline two"));
        for (var sheet : List.of(Sheets.excel(Sheets.toExcel("Entries", rows)), Sheets.csv(Sheets.text(Sheets.toCsv(rows))))) {
            var row = SheetRows.read(sheet).orElseThrow().getFirst();
            assertThat(row).returns(LocalDate.of(2027, 1, 5), SheetRows.Row::date).returns(LocalTime.of(9, 15), SheetRows.Row::time)
                    .returns(TxnType.INCOME, SheetRows.Row::type).returns(25009L, SheetRows.Row::amount).returns("=HYPERLINK(\"x\"), தேநீர் line two", SheetRows.Row::note);
        }
        assertThat(Sheets.text(Sheets.toCsv(rows))).as("never a live formula").contains("\"'=HYPERLINK");
    }
}
