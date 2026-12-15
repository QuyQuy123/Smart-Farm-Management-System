package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.ChangePasswordRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.CustomerRepository;
import com.farmshift.backendFarmShift.service.impl.UserServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("changePassword")
class ChangePasswordUnitTest {
    @Mock AccountRepository accountRepository;
    @Mock CustomerRepository customerRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks UserServiceImpl service;

    @Test
    @DisplayName("changePassword / UTCID01 — change password with correct current password succeeds")
    void changePasswordWithCorrectCurrentPasswordSucceeds() {
        Account account = account();
        when(accountRepository.findByEmail(account.getEmail())).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("123456", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass123")).thenReturn("new-hash");

        assertDoesNotThrow(() -> service.changePassword(account.getEmail(), request("123456", "NewPass123")));
        assertEquals("new-hash", account.getPassword()); verify(accountRepository).save(account);
    }

    @Test
    @DisplayName("changePassword / UTCID03 — change password with wrong current password is rejected")
    void changePasswordWithWrongCurrentPasswordIsRejected() {
        Account account = account(); when(accountRepository.findByEmail(account.getEmail())).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("123456789", "old-hash")).thenReturn(false);
        var error = assertThrows(com.farmshift.backendFarmShift.exception.BadRequestException.class,
                () -> service.changePassword(account.getEmail(), request("123456789", "NewPass123")));
        assertEquals("Mật khẩu hiện tại không chính xác.", error.getMessage());
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("changePassword / UTCID02 — blank current password is rejected by bean validation")
    void blankCurrentPasswordIsRejectedByBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("", "NewPass123")).isEmpty());
    }

    @Test
    @DisplayName("changePassword / UTCID05 — new password shorter than eight characters is rejected by bean validation")
    void newPasswordShorterThanEightCharactersIsRejectedByBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("123456", "NewPass")).isEmpty());
    }

    @Test
    @DisplayName("changePassword / UTCID04 — blank new password is rejected by bean validation")
    void blankNewPasswordIsRejectedByBeanValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("123456", "")).isEmpty());
    }

    @Test
    @DisplayName("changePassword / UTCID06 — password containing whitespace is rejected by validation")
    void passwordContainingWhitespaceIsRejectedByValidation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("123456", "   NewPass123   ")).isEmpty(),
                "Passwords containing whitespace must be rejected.");
    }

    @Test
    @DisplayName("changePassword / UTCID07 — rejects a password above the API length limit")
    void rejectsOverlengthPassword() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(request("123456", "P".repeat(255))).isEmpty(),
                "Password length must not exceed the documented maximum.");
    }

    private static Account account() { Account a = new Account(); a.setEmail("dg.hungdung@gmail.com"); a.setPassword("old-hash"); return a; }
    private static ChangePasswordRequest request(String current, String next) { return new ChangePasswordRequest(current, next); }
}
