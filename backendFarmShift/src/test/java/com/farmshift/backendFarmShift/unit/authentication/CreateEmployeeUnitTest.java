package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.EmployeeCreateRequest;
import com.farmshift.backendFarmShift.entity.Customer;
import com.farmshift.backendFarmShift.entity.Role;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.CustomerRepository;
import com.farmshift.backendFarmShift.repository.RoleRepository;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.impl.EmployeeServiceImpl;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static com.farmshift.backendFarmShift.unit.RequestContract.assertViolation;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("createEmployee")
class CreateEmployeeUnitTest {
    @Mock AccountRepository accountRepository;
    @Mock CustomerRepository customerRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks EmployeeServiceImpl service;

    @ParameterizedTest(name = "createEmployee / {0} — saves the worker with a normalized name")
    @CsvSource({"UTCID01,Unit Test Worker", "UTCID02,'  Unit Test Worker  '"})
    void savesWorker(String id, String submittedName) {
        Role worker = role(RoleNames.FARM_WORKER);
        when(accountRepository.existsByEmailIgnoreCase("unit.worker.101@smartfarm.com")).thenReturn(false);
        when(roleRepository.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(worker));
        when(passwordEncoder.encode("Worker123")).thenReturn("encoded");
        when(accountRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(customerRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.createEmployee(create(submittedName, "unit.worker.101@smartfarm.com", "0912345678", RoleNames.FARM_WORKER, "Worker123"));

        assertEquals("Unit Test Worker", response.getFullName());
        assertEquals("unit.worker.101@smartfarm.com", response.getEmail());
        assertEquals(RoleNames.FARM_WORKER, response.getRoleName());
        assertTrue(response.getIsActive());
        verify(customerRepository).save(argThat(c -> "0912345678".equals(c.getPhone())));
    }

    @Test
    @DisplayName("createEmployee / UTCID17 — stores the selected accountant role")
    void createsAccountant() {
        Role accountant = role(RoleNames.ACCOUNTANT);
        when(accountRepository.existsByEmailIgnoreCase("unit.accountant.101@smartfarm.com")).thenReturn(false);
        when(roleRepository.findByName(RoleNames.ACCOUNTANT)).thenReturn(Optional.of(accountant));
        when(passwordEncoder.encode("Accountant123")).thenReturn("encoded");
        when(accountRepository.save(any())).thenAnswer(i -> i.getArgument(0)); when(customerRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        var response = service.createEmployee(create("Unit Test Accountant", "unit.accountant.101@smartfarm.com", "0987654321", RoleNames.ACCOUNTANT, "Accountant123"));
        assertEquals(RoleNames.ACCOUNTANT, response.getRoleName());
    }

    @Test
    @DisplayName("createEmployee / UTCID13 — uses the default password for empty input")
    void usesDefaultPassword() {
        when(accountRepository.existsByEmailIgnoreCase("unit.worker.102@smartfarm.com")).thenReturn(false);
        when(roleRepository.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(role(RoleNames.FARM_WORKER)));
        when(passwordEncoder.encode("123456")).thenReturn("encoded-default");
        when(accountRepository.save(any())).thenAnswer(i -> i.getArgument(0)); when(customerRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        service.createEmployee(create("Default Password Worker", "unit.worker.102@smartfarm.com", null, RoleNames.FARM_WORKER, ""));
        verify(passwordEncoder).encode("123456");
    }

    @Test
    @DisplayName("createEmployee / UTCID08 — rejects an existing email")
    void rejectsDuplicateEmail() {
        when(accountRepository.existsByEmailIgnoreCase("congnhan@smartfarm.com")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.createEmployee(create("Duplicate Email Worker", "congnhan@smartfarm.com", "0916735678", RoleNames.FARM_WORKER, "Worker123")));
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("createEmployee / UTCID05 — rejects an invalid email")
    void rejectsInvalidEmail() {
        var request = create("Invalid Email Worker", "mienbinh", "0918295678", RoleNames.FARM_WORKER, "Worker123");
        assertViolation(request, "email");
    }

    @Test
    @DisplayName("createEmployee / UTCID14 — rejects a five-character password")
    void rejectsShortPassword() {
        when(accountRepository.existsByEmailIgnoreCase("unit.worker.104@smartfarm.com")).thenReturn(false);
        when(roleRepository.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(role(RoleNames.FARM_WORKER)));
        assertThrows(BadRequestException.class, () -> service.createEmployee(create("Short Password Worker", "unit.worker.104@smartfarm.com", "0912211678", RoleNames.FARM_WORKER, "12345")));
    }

    @Test
    @DisplayName("createEmployee / supplementary — rejects a nine-digit phone number")
    void rejectsNineDigitPhone() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        var violations = validator.validate(create("Invalid Phone Worker", "unit.worker.105@smartfarm.com", "091234567", RoleNames.FARM_WORKER, "Worker123"));
        assertFalse(violations.isEmpty());
        assertEquals("Số điện thoại phải có 10 hoặc 11 chữ số.", violations.iterator().next().getMessage());
    }

    @Test
    @DisplayName("createEmployee / UTCID03 — requires a name")
    void requiresFullName() {
        var request = create(null, "unit.worker.106@smartfarm.com", "0912735678", RoleNames.FARM_WORKER, "Worker123");
        assertViolation(request, "fullName");
    }

    @Test
    @DisplayName("createEmployee / UTCID16 — rejects an overlength initial password")
    void rejectsExcessivePassword() {
        var request = create("Unit Test Worker", "unit.worker.107@smartfarm.com", "0912351278", RoleNames.FARM_WORKER, "P".repeat(256));
        assertViolation(request, "password");
    }

    @Test
    @DisplayName("createEmployee / UTCID10 — rejects a phone number in use")
    void rejectsDuplicatePhone() {
        when(accountRepository.existsByEmailIgnoreCase("unit.worker.111@smartfarm.com")).thenReturn(false);
        lenient().when(roleRepository.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(role(RoleNames.FARM_WORKER)));
        Customer existingCustomer = new Customer(); existingCustomer.setPhone("0912345678");
        lenient().when(customerRepository.findAll(any(Specification.class))).thenReturn(List.of(existingCustomer));
        lenient().when(passwordEncoder.encode("Worker123")).thenReturn("encoded");
        lenient().when(accountRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        lenient().when(customerRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThrows(ConflictException.class, () -> service.createEmployee(create(
                "Duplicate Phone Number", "unit.worker.111@smartfarm.com", "0912345678", RoleNames.FARM_WORKER, "Worker123")));
    }

    @Test
    @DisplayName("createEmployee / UTCID15 — rejects whitespace in the initial password")
    void rejectsWhitespaceInPassword() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        var req = create("Whitespace Pass", "unit.worker.112@smartfarm.com", "0912345679", RoleNames.FARM_WORKER, " 123456 ");
        assertFalse(validator.validate(req).isEmpty());

        when(accountRepository.existsByEmailIgnoreCase("unit.worker.112@smartfarm.com")).thenReturn(false);
        when(roleRepository.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(role(RoleNames.FARM_WORKER)));
        assertThrows(com.farmshift.backendFarmShift.exception.BadRequestException.class, () -> service.createEmployee(req));
    }

    @ParameterizedTest(name = "createEmployee / {0} — rejects invalid {1}")
    @CsvSource({"UTCID04,fullName,TOO_LONG", "UTCID06,email,mienbinh@smartfarm. com",
            "UTCID07,email,TOO_LONG", "UTCID09,email,NULL", "UTCID11,phone,abcd"})
    void rejectsInvalidStaffFields(String id, String field, String input) {
        var request = create("Nguyễn Văn A", "mienbinh@smartfarm.com", "0965122004", RoleNames.FARM_WORKER, "Test123@");
        switch (field) {
            case "fullName" -> request.setFullName("A".repeat(256));
            case "email" -> request.setEmail(switch (input) {
                case "TOO_LONG" -> "a".repeat(64) + "@" + "b".repeat(61) + "." + "c".repeat(61) + "." + "d".repeat(63) + ".com";
                case "NULL" -> null;
                default -> input;
            });
            case "phone" -> request.setPhone(input);
            default -> throw new IllegalArgumentException(field);
        }

        assertViolation(request, field);
    }

    private static Role role(String name) { Role role = new Role(); role.setId(7L); role.setName(name); return role; }
    private static EmployeeCreateRequest create(String name, String email, String phone, String role, String password) {
        return EmployeeCreateRequest.builder().fullName(name).email(email).phone(phone).roleName(role).password(password).build();
    }
}
