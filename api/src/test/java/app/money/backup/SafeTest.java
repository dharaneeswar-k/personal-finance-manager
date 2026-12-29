package app.money.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.money.backup.Safe.Lock;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SafeTest {
    private static final byte[] TEXT = "₹1,234.56 for tea".getBytes(StandardCharsets.UTF_8);

    @Test
    void onlyTheRightPasswordOpensIt() throws Exception {
        Lock lock = Safe.lockFor("a long password");
        byte[] file = Safe.close(TEXT, lock);
        assertThat(new String(file, StandardCharsets.ISO_8859_1)).startsWith("MONEYBK1").doesNotContain("tea");
        assertThat(Safe.open(file, "a long password")).isEqualTo(TEXT);
        assertThatThrownBy(() -> Safe.open(file, "a long passwore")).isInstanceOf(Safe.WrongPassword.class);
        assertThat(Safe.close(TEXT, lock)).as("never the same twice").isNotEqualTo(file);
    }

    @Test
    void everyChangedByteIsNoticed() {
        byte[] file = Safe.close(TEXT, Safe.lockFor("a long password"));
        for (int at : new int[] {13, 30, file.length - 1}) {
            byte[] changed = file.clone();
            changed[at] ^= 1;
            assertThatThrownBy(() -> Safe.open(changed, "a long password")).as("byte " + at).isInstanceOf(Safe.WrongPassword.class);
        }
        assertThatThrownBy(() -> Safe.open("Date,Amount\n".repeat(10).getBytes(StandardCharsets.UTF_8), "x")).isInstanceOf(Safe.NotABackup.class);
        assertThatThrownBy(() -> Safe.open(new byte[3], "x")).isInstanceOf(Safe.NotABackup.class);
        byte[] slow = file.clone();
        slow[8] = 127; // a made-up number of rounds that would keep the server busy for hours
        assertThatThrownBy(() -> Safe.open(slow, "x")).isInstanceOf(Safe.NotABackup.class);
    }
}
