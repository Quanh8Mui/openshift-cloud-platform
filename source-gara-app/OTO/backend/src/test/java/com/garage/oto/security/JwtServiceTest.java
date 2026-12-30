package com.garage.oto.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.garage.oto.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private JwtService jwtService;

  @BeforeEach
  void setUp() {
    AppProperties appProperties = new AppProperties();
    appProperties.getJwt().setSecret("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
    appProperties.getJwt().setExpirationMs(3600000); // 1 hour
    jwtService = new JwtService(appProperties);
  }

  @Test
  @DisplayName("generateToken() should create valid token and extract correct email")
  void shouldGenerateAndExtractEmail() {
    String email = "customer@garage.local";
    String token = jwtService.generateToken(email);

    assertThat(token).isNotBlank();
    assertThat(jwtService.extractEmail(token)).isEqualTo(email);
    assertThat(jwtService.isTokenValid(token, email)).isTrue();
  }

  @Test
  @DisplayName("isTokenValid() should return false when email does not match")
  void shouldReturnFalseForMismatchedEmail() {
    String token = jwtService.generateToken("user1@garage.local");

    assertThat(jwtService.isTokenValid(token, "user2@garage.local")).isFalse();
  }

  @Test
  @DisplayName("isTokenValid() should return false for malformed token")
  void shouldReturnFalseForMalformedToken() {
    assertThat(jwtService.isTokenValid("invalid.token.string", "user@garage.local")).isFalse();
  }
}
