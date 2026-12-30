package com.garage.oto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.garage.oto.domain.Role;
import com.garage.oto.domain.User;
import com.garage.oto.dto.auth.AuthResponse;
import com.garage.oto.dto.auth.LoginRequest;
import com.garage.oto.dto.auth.RegisterRequest;
import com.garage.oto.dto.auth.UserMeResponse;
import com.garage.oto.repository.UserRepository;
import com.garage.oto.security.JwtService;
import com.garage.oto.web.ApiException;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  @Mock
  private UserRepository userRepository;

  @Mock
  private PasswordEncoder passwordEncoder;

  @Mock
  private JwtService jwtService;

  @Mock
  private AuthenticationManager authenticationManager;

  @InjectMocks
  private AuthService authService;

  @Test
  @DisplayName("register() should save new customer and return token")
  void shouldRegisterNewCustomerSuccessfully() {
    RegisterRequest req = new RegisterRequest("newcustomer@test.com", "Password123", "Nguyễn Văn Test", "0901234567");

    when(userRepository.existsByEmailIgnoreCase(req.email())).thenReturn(false);
    when(passwordEncoder.encode(req.password())).thenReturn("hashed_password");
    when(jwtService.generateToken(req.email().toLowerCase())).thenReturn("mocked_jwt_token");

    AuthResponse res = authService.register(req);

    assertThat(res).isNotNull();
    assertThat(res.token()).isEqualTo("mocked_jwt_token");
    assertThat(res.email()).isEqualTo(req.email().toLowerCase());
    assertThat(res.fullName()).isEqualTo("Nguyễn Văn Test");
    assertThat(res.role()).isEqualTo(Role.CUSTOMER);

    verify(userRepository).save(any(User.class));
  }

  @Test
  @DisplayName("register() should throw CONFLICT when email already exists")
  void shouldThrowConflictWhenEmailExists() {
    RegisterRequest req = new RegisterRequest("exist@test.com", "Password123", "Test", "0901234567");

    when(userRepository.existsByEmailIgnoreCase(req.email())).thenReturn(true);

    assertThatThrownBy(() -> authService.register(req))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
        .hasMessageContaining("Email already registered");
  }

  @Test
  @DisplayName("login() should return token when credentials are valid")
  void shouldLoginSuccessfully() {
    LoginRequest req = new LoginRequest("user@test.com", "Pass123");
    User user = new User();
    user.setId(1L);
    user.setEmail("user@test.com");
    user.setFullName("User Test");
    user.setRole(Role.CUSTOMER);

    when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
    when(jwtService.generateToken("user@test.com")).thenReturn("valid_token");

    AuthResponse res = authService.login(req);

    assertThat(res).isNotNull();
    assertThat(res.token()).isEqualTo("valid_token");
    assertThat(res.email()).isEqualTo("user@test.com");
    verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
  }

  @Test
  @DisplayName("login() should throw BadCredentialsException when password is wrong")
  void shouldThrowWhenPasswordWrong() {
    LoginRequest req = new LoginRequest("user@test.com", "WrongPass");

    when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
        .thenThrow(new BadCredentialsException("Bad credentials"));

    assertThatThrownBy(() -> authService.login(req))
        .isInstanceOf(BadCredentialsException.class);
  }

  @Test
  @DisplayName("me() should return user info")
  void shouldReturnUserMe() {
    User user = new User();
    user.setId(5L);
    user.setEmail("testme@garage.local");
    user.setFullName("Test Me");
    user.setPhone("0988888888");
    user.setRole(Role.STAFF);

    UserMeResponse res = authService.me(user);

    assertThat(res.id()).isEqualTo(5L);
    assertThat(res.email()).isEqualTo("testme@garage.local");
    assertThat(res.fullName()).isEqualTo("Test Me");
    assertThat(res.role()).isEqualTo(Role.STAFF);
  }
}
