package com.anish.taskmanager;

import com.anish.taskmanager.security.JwtService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test: no Spring context, just the class. */
class JwtServiceTest {

    private static final String SECRET = "dGVzdC1zZWNyZXQtZm9yLXVuaXQtdGVzdHMtb25seS0xMjM0NTY3ODkw";

    @Test
    void tokenRoundTrip() {
        JwtService jwt = new JwtService(SECRET, 60);
        String token = jwt.generateToken("anish@example.com");
        assertThat(jwt.extractEmail(token)).isEqualTo("anish@example.com");
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService jwt = new JwtService(SECRET, 60);
        String token = jwt.generateToken("anish@example.com");
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "BB" : "AA");
        assertThat(jwt.extractEmail(tampered)).isNull();
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService jwt = new JwtService(SECRET, -1); // already expired when created
        assertThat(jwt.extractEmail(jwt.generateToken("anish@example.com"))).isNull();
    }

    @Test
    void tokenFromDifferentSecretIsRejected() {
        JwtService other = new JwtService("YW5vdGhlci1zZWNyZXQta2V5LXRoYXQtaXMtbG9uZy1lbm91Z2gtMTIzNDU=", 60);
        String token = other.generateToken("anish@example.com");
        assertThat(new JwtService(SECRET, 60).extractEmail(token)).isNull();
    }
}
