package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.ForgotPasswordRequest;
import com.farmshift.backendFarmShift.dto.request.LoginRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.entity.OtpToken;
import com.farmshift.backendFarmShift.entity.Role;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.OtpTokenRepository;
import com.farmshift.backendFarmShift.security.JwtProvider;
import com.farmshift.backendFarmShift.service.EmailService;
import com.farmshift.backendFarmShift.service.impl.AuthServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthenticationUnitTest {
    private static final String EMAIL = "mienbinh@smartfarm.com";
    private static final String DISABLED = "hung@smartfarm.com";
    private static final String PASSWORD = "123456";
    private static final ValidatorFactory VALIDATION = Validation.buildDefaultValidatorFactory();

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final OtpTokenRepository tokens = mock(OtpTokenRepository.class);
    private final EmailService mail = mock(EmailService.class);
    private final JwtProvider jwt = mock(JwtProvider.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AuthServiceImpl service = new AuthServiceImpl(
            new ProviderManager(provider()), jwt, accounts, tokens, encoder, mail);

    @AfterAll
    static void closeValidator() {
        VALIDATION.close();
    }

    private DaoAuthenticationProvider provider() {
        var provider = new DaoAuthenticationProvider();
        provider.setPasswordEncoder(encoder);
        provider.setUserDetailsService(email -> User.withUsername(email)
                .password(encoder.encode(PASSWORD))
                .authorities("ROLE_FARM_OWNER")
                .disabled(DISABLED.equals(email))
                .build());
        return provider;
    }

    @Nested
    @DisplayName("login")
    class Login {
        @Test
        @DisplayName("login / UTCID01 — valid account returns token and role")
        void loginWithValidCredentials() {
            var role = new Role();
            role.setName("ROLE_FARM_OWNER");
            var account = new Account();
            account.setRole(role);
            account.setEmail(EMAIL);
            when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));
            when(jwt.generateToken(any())).thenReturn("signed-test-token");

            var result = service.login(login(EMAIL, PASSWORD));

            assertAll(
                    () -> assertEquals("signed-test-token", result.getAccessToken()),
                    () -> assertEquals(EMAIL, result.getEmail()),
                    () -> assertEquals("ROLE_FARM_OWNER", result.getRole()));
        }

        @Test
        @DisplayName("login / UTCID02 — disabled account cannot sign in")
        void rejectsDisabledAccount() {
            assertThrows(DisabledException.class, () -> service.login(login(DISABLED, PASSWORD)));
            verifyNoInteractions(jwt);
        }

        @ParameterizedTest(name = "login / {0} — invalid {3}")
        @CsvSource(value = {
                "UTCID03, student123, 123456, email",
                "UTCID04, 'mienbinh@smartfarm.   com', 123456, email",
                "UTCID05, LONG_EMAIL, 123456, email",
                "UTCID06, NULL, 123456, email",
                "UTCID09, mienbinh@smartfarm.com, NULL, password"
        }, nullValues = "NULL")
        void rejectsInvalidLoginFields(String id, String email, String password, String property) {
            assertInvalid(login(expandEmail(email), password), property);
        }

        @ParameterizedTest(name = "login / {0} — password does not authenticate")
        @CsvSource({"UTCID07, Wrong123", "UTCID08, ' Test123@ '"})
        void rejectsWrongPassword(String id, String password) {
            assertThrows(BadCredentialsException.class, () -> service.login(login(EMAIL, password)));
            verifyNoInteractions(jwt);
        }
    }

    @Nested
    @DisplayName("forgotPassword")
    class ForgotPassword {
        @Test
        @DisplayName("forgotPassword / UTCID01 — sends the OTP saved for the registered account")
        void issuesOtp() {
            String email = "dg.hungdung@gmail.com";
            var account = new Account();
            account.setIsActive(true);
            when(accounts.existsByEmail(email)).thenReturn(true);
            when(accounts.findByEmail(email)).thenReturn(Optional.of(account));

            service.requestPasswordReset(reset(email));

            var captured = ArgumentCaptor.forClass(OtpToken.class);
            verify(tokens).invalidateAllByEmail(email);
            verify(tokens).save(captured.capture());
            var otp = captured.getValue();
            assertEquals(email, otp.getEmail());
            assertTrue(otp.getCode().matches("[0-9]{6}"));
            assertFalse(otp.isUsed());
            verify(mail).sendOtpEmail(email, otp.getCode());
        }

        @Test
        @DisplayName("forgotPassword / UTCID02 — disabled account receives no OTP")
        void disabledAccountCannotReset() {
            var account = new Account();
            account.setIsActive(false);
            when(accounts.existsByEmail(DISABLED)).thenReturn(true);
            when(accounts.findByEmail(DISABLED)).thenReturn(Optional.of(account));

            assertThrows(BadRequestException.class, () -> service.requestPasswordReset(reset(DISABLED)));
            verifyNoInteractions(tokens, mail);
        }

        @Test
        @DisplayName("forgotPassword / UTCID04 — email without an account receives no OTP")
        void unknownAccountCannotReset() {
            assertThrows(ResourceNotFoundException.class,
                    () -> service.requestPasswordReset(reset("student15@fpt.edu.vn")));
            verifyNoInteractions(tokens, mail);
        }

        @ParameterizedTest(name = "forgotPassword / {0} — rejects invalid email")
        @CsvSource(value = {"UTCID03, binhsmartfarm", "UTCID05, 'mienbinh@smartfarm.  com'",
                "UTCID06, LONG_EMAIL", "UTCID07, NULL"}, nullValues = "NULL")
        void rejectsInvalidResetEmail(String id, String email) {
            assertInvalid(reset(expandEmail(email)), "email");
        }
    }

    private static void assertInvalid(Object request, String property) {
        var violations = VALIDATION.getValidator().validate(request);
        assertTrue(violations.stream().anyMatch(v -> property.equals(v.getPropertyPath().toString())),
                violations::toString);
    }

    private static String expandEmail(String email) {
        return "LONG_EMAIL".equals(email) ? "a".repeat(244) + "@example.com" : email;
    }

    private static LoginRequest login(String email, String password) {
        var request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private static ForgotPasswordRequest reset(String email) {
        var request = new ForgotPasswordRequest();
        request.setEmail(email);
        return request;
    }
}
