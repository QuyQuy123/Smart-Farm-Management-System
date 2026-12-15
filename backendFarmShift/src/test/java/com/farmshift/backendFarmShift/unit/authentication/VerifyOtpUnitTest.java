package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.VerifyOtpRequest;
import com.farmshift.backendFarmShift.entity.OtpToken;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.OtpTokenRepository;
import com.farmshift.backendFarmShift.security.JwtProvider;
import com.farmshift.backendFarmShift.service.EmailService;
import com.farmshift.backendFarmShift.service.impl.AuthServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("verifyOtp (supplementary)")
class VerifyOtpUnitTest {
    @Mock AuthenticationManager authenticationManager;
    @Mock JwtProvider jwtProvider;
    @Mock AccountRepository accountRepository;
    @Mock OtpTokenRepository otpTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock EmailService emailService;
    @InjectMocks AuthServiceImpl service;

    @Test
    @DisplayName("verifyOtp / supplementary — verify current six digit otp succeeds without consuming it")
    void verifyCurrentSixDigitOtpSucceedsWithoutConsumingIt() {
        OtpToken token = otp("623368"); stubToken("dg.hungdung@gmail.com", token);
        assertDoesNotThrow(() -> service.verifyOtp(request("dg.hungdung@gmail.com", "623368")));
        assertFalse(token.isUsed());
        verify(otpTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("verifyOtp / supplementary — verify incorrect otp is rejected")
    void verifyIncorrectOtpIsRejected() {
        stubToken("dg.hungdung@gmail.com", otp("623368"));
        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.verifyOtp(request("dg.hungdung@gmail.com", "000000")));
        assertEquals("Mã xác thực không hợp lệ. Vui lòng thử lại.", error.getMessage());
    }

    @Test
    @DisplayName("verifyOtp / supplementary — five digit otp is rejected by bean validation")
    void fiveDigitOtpIsRejectedByBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("dg.hungdung@gmail.com", "12345")).isEmpty());
    }

    @Test
    @DisplayName("verifyOtp / supplementary — nondigit otp is rejected by bean validation")
    void nondigitOtpIsRejectedByBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("dg.hungdung@gmail.com", "12A456")).isEmpty());
    }

    @Test
    @DisplayName("verifyOtp / supplementary — inactive account cannot verify otp")
    void inactiveAccountCannotVerifyOtp() {
        stubToken("hung@smartfarm.com", otp("623368"));
        com.farmshift.backendFarmShift.entity.Account inactive = new com.farmshift.backendFarmShift.entity.Account();
        inactive.setEmail("hung@smartfarm.com"); inactive.setIsActive(false);
        lenient().when(accountRepository.findByEmail("hung@smartfarm.com")).thenReturn(Optional.of(inactive));

        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.verifyOtp(request("hung@smartfarm.com", "623368")));

        assertEquals("Tài khoản đang bị vô hiệu hóa.", error.getMessage());
    }

    @Test
    @DisplayName("verifyOtp / supplementary — expired otp is not returned by valid token lookup")
    void expiredOtpIsNotReturnedByValidTokenLookup() {
        when(otpTokenRepository.findTopByEmailAndUsedFalseAndExpiresAtAfterOrderByCreatedAtDesc(eq("dg.hungdung@gmail.com"), any()))
                .thenReturn(Optional.empty());
        assertThrows(BadRequestException.class, () -> service.verifyOtp(request("dg.hungdung@gmail.com", "623368")));
    }

    private void stubToken(String email, OtpToken token) {
        when(otpTokenRepository.findTopByEmailAndUsedFalseAndExpiresAtAfterOrderByCreatedAtDesc(eq(email), any()))
                .thenReturn(Optional.of(token));
    }
    private static OtpToken otp(String code) {
        return OtpToken.builder().email("dg.hungdung@gmail.com").code(code)
                .expiresAt(LocalDateTime.now().plusMinutes(5)).used(false).build();
    }
    private static VerifyOtpRequest request(String email, String otp) {
        VerifyOtpRequest request = new VerifyOtpRequest(); request.setEmail(email); request.setOtp(otp); return request;
    }
}
