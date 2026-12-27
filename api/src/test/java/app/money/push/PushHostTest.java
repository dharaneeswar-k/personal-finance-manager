package app.money.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PushHostTest {
    @ParameterizedTest
    @CsvSource({"https://web.push.apple.com/abc,true", "https://fcm.googleapis.com/x,true", "http://web.push.apple.com/abc,false", "https://push.apple.com.evil.example/x,false",
            "https://evilpush.apple.com/x,false", "https://web.push.apple.com:8443/x,false", "https://a@web.push.apple.com/x,false", "http://db:5432/,false", "nonsense url,false"})
    void onlyRealNotificationServices(String url, boolean fine) {
        assertThat(PushService.allowed(url, List.of("push.apple.com", "fcm.googleapis.com"))).isEqualTo(fine);
    }
}
