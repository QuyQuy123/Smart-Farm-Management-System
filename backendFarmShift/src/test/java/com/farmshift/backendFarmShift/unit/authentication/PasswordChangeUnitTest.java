package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.ChangePasswordRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.CustomerRepository;
import com.farmshift.backendFarmShift.service.impl.UserServiceImpl;
import com.farmshift.backendFarmShift.unit.RequestContract;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static com.farmshift.backendFarmShift.unit.RequestContract.Outcome.VIOLATION;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("changePassword")
class PasswordChangeUnitTest {
    private static final String EMAIL = "owner@example.test";
    private static final String CURRENT = "OldPass123";
    private static final String NEXT = "Newpass123@";

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UserServiceImpl service = new UserServiceImpl(accounts, mock(CustomerRepository.class), encoder);

    @Test
    @DisplayName("changePassword / UTCID01 — stores an encoded replacement password")
    void changesPassword() {
        var account = storedAccount();

        service.changePassword(EMAIL, new ChangePasswordRequest(CURRENT, NEXT));

        assertTrue(encoder.matches(NEXT, account.getPassword()));
        assertFalse(encoder.matches(CURRENT, account.getPassword()));
        verify(accounts).save(account);
    }

    @Test
    @DisplayName("changePassword / UTCID03 — wrong current password leaves the account unchanged")
    void rejectsWrongCurrentPassword() {
        var account = storedAccount();

        assertThrows(BadRequestException.class,
                () -> service.changePassword(EMAIL, new ChangePasswordRequest("Wrong123", NEXT)));

        assertTrue(encoder.matches(CURRENT, account.getPassword()));
        verify(accounts, never()).save(any());
    }

    @ParameterizedTest(name = "changePassword / {0} — rejects invalid {1}")
    @CsvSource(value = {
        "UTCID02,currentPassword,NULL",
        "UTCID04,newPassword,NULL",
        "UTCID05,newPassword,54321",
        "UTCID06,newPassword,' Test123@ '",
        "UTCID07,newPassword,OVER_LIMIT",
        "UTCID11,newPassword,' NewPass123 '"
    }, nullValues = "NULL")
    void rejectsMalformedPassword(String id, String property, String value) throws Exception {
        String jsonValue = value == null ? "null"
                : "\"" + ("OVER_LIMIT".equals(value) ? "A".repeat(256) : value) + "\"";
        RequestContract.check(ChangePasswordRequest.class,
                "{\"currentPassword\":\"OldPass123\",\"newPassword\":\"Newpass123@\"}",
                "{\"" + property + "\":" + jsonValue + "}", VIOLATION, property);
    }

    // UTCID08, UTCID09 and UTCID10 are handled by AccountView before the API call.

    private Account storedAccount() {
        var account = new Account();
        account.setEmail(EMAIL);
        account.setPassword(encoder.encode(CURRENT));
        when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        return account;
    }
}
