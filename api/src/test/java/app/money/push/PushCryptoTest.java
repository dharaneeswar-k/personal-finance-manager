package app.money.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class PushCryptoTest {
    /** The example at the end of RFC 8291. */
    @Test
    void matchesTheExampleInTheStandard() throws Exception {
        var parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        var secret = KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(
                new BigInteger(1, bytes("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")), parameters.getParameterSpec(ECParameterSpec.class)));
        var once = new KeyPair(PushCrypto.publicKey(bytes("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")), secret);
        byte[] sent = PushCrypto.encrypt("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                bytes("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
                bytes("BTBZMqHH6r4Tts7J_aSIgg"), once, bytes("DGv6ra1nlYgDCS1FRnbzlw"));
        assertThat(PushCrypto.base64(sent)).isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void theSenderNoteCanBeChecked() throws Exception {
        KeyPair keys = PushCrypto.newKeys();
        String[] token = PushCrypto.token("https://web.push.apple.com", 1_800_000_000L, "https://money.example", keys.getPrivate()).split("\\.");
        assertThat(new String(bytes(token[1]), StandardCharsets.UTF_8)).isEqualTo("{\"aud\":\"https://web.push.apple.com\",\"exp\":1800000000,\"sub\":\"https://money.example\"}");
        var check = Signature.getInstance("SHA256withECDSAinP1363Format");
        check.initVerify(PushCrypto.publicKey(PushCrypto.point((ECPublicKey) keys.getPublic())));
        check.update((token[0] + "." + token[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(check.verify(bytes(token[2]))).isTrue();
    }

    @Test
    void amountsAreNotOnTheLockScreen() {
        assertThat(PushService.hide("₹2,400.50 at Shopping is more than usual")).isEqualTo("₹••• at Shopping is more than usual");
    }

    private static byte[] bytes(String s) {
        return Base64.getUrlDecoder().decode(s);
    }
}
