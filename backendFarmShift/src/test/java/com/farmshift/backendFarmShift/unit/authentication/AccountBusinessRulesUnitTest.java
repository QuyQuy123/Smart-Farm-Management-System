package com.farmshift.backendFarmShift.unit.authentication;

import com.farmshift.backendFarmShift.dto.request.EmployeeCreateRequest;
import com.farmshift.backendFarmShift.dto.request.EmployeeUpdateRequest;
import com.farmshift.backendFarmShift.dto.request.UpdateProfileRequest;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.entity.Customer;
import com.farmshift.backendFarmShift.entity.Role;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.CustomerRepository;
import com.farmshift.backendFarmShift.repository.RoleRepository;
import com.farmshift.backendFarmShift.security.RoleNames;
import com.farmshift.backendFarmShift.service.impl.EmployeeServiceImpl;
import com.farmshift.backendFarmShift.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountBusinessRulesUnitTest {
    private static final String OWNER = "binhmien@smartfarm.com";
    private static final String CONFLICTING_EMAIL = "ketoan@smartfarm.com";
    private static final String CONFLICTING_PHONE = "0123456789";
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final EmployeeServiceImpl employees = new EmployeeServiceImpl(accounts, customers, roles, encoder);
    private final UserServiceImpl profiles = new UserServiceImpl(accounts, customers, encoder);
    private final Account employee = new Account();
    private final Account owner = new Account();

    @BeforeEach
    void testAccounts() {
        employee.setId(1L);
        employee.setEmail("worker@example.test");
        employee.setRole(role(RoleNames.FARM_WORKER));
        employee.setIsActive(true);
        owner.setId(2L);
        owner.setEmail(OWNER);
        owner.setRole(role(RoleNames.FARM_OWNER));
        when(accounts.findById(1L)).thenReturn(Optional.of(employee));
        when(accounts.findByEmail(OWNER)).thenReturn(Optional.of(owner));
        when(roles.findByName(RoleNames.FARM_WORKER)).thenReturn(Optional.of(role(RoleNames.FARM_WORKER)));
        when(roles.findByName(RoleNames.ACCOUNTANT)).thenReturn(Optional.of(role(RoleNames.ACCOUNTANT)));
        when(accounts.save(any(Account.class))).thenAnswer(call -> {
            Account saved = call.getArgument(0);
            if (saved.getId() == null) saved.setId(3L);
            return saved;
        });
        when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest(name = "{0} / UTCID08 — existing email is rejected")
    @CsvSource({"createEmployee,false", "updateEmployee,true"})
    void rejectsDuplicateEmployeeEmail(String sheet, boolean update) {
        when(accounts.existsByEmailIgnoreCase(CONFLICTING_EMAIL)).thenReturn(true);
        when(accounts.existsByEmailIgnoreCaseAndIdNot(CONFLICTING_EMAIL, 1L)).thenReturn(true);

        var error = assertThrows(ConflictException.class, () -> {
            if (update) employees.updateEmployee(1L, updateRequest(CONFLICTING_EMAIL, null, RoleNames.FARM_WORKER, true));
            else employees.createEmployee(createRequest(CONFLICTING_EMAIL, null, "Test123@", RoleNames.FARM_WORKER));
        });

        assertEquals("email", error.getField());
        verify(accounts, never()).save(any());
    }

    @ParameterizedTest(name = "{0} / {1} — duplicate phone belongs to another account")
    @CsvSource({"createEmployee,UTCID10", "updateEmployee,UTCID10", "updateProfile,UTCID09"})
    void rejectsDuplicatePhone(String sheet, String id) {
        var differentCustomer = new Customer();
        var differentAccount = new Account();
        differentAccount.setId(99L);
        differentCustomer.setAccount(differentAccount);
        differentCustomer.setPhone(CONFLICTING_PHONE);
        when(customers.findAll(org.mockito.ArgumentMatchers.<Specification<Customer>>any()))
                .thenReturn(List.of(differentCustomer));

        var error = assertThrows(ConflictException.class, () -> {
            switch (sheet) {
                case "createEmployee" -> employees.createEmployee(
                        createRequest("new@example.test", CONFLICTING_PHONE, "Test123@", RoleNames.FARM_WORKER));
                case "updateEmployee" -> employees.updateEmployee(1L,
                        updateRequest("worker@example.test", CONFLICTING_PHONE, RoleNames.FARM_WORKER, true));
                default -> profiles.updateProfile(OWNER, profile(OWNER, CONFLICTING_PHONE));
            }
        });

        assertEquals("phone", error.getField());
        verify(accounts, never()).save(any());
        verify(customers, never()).save(any());
    }

    @Test
    @DisplayName("updateProfile / UTCID07 — email in use cannot replace the owner's email")
    void rejectsConflictingProfileEmail() {
        when(accounts.existsByEmailIgnoreCaseAndIdNot(CONFLICTING_EMAIL, 2L)).thenReturn(true);

        var error = assertThrows(ConflictException.class,
                () -> profiles.updateProfile(OWNER, profile(CONFLICTING_EMAIL, "0965122005")));

        assertEquals("email", error.getField());
        assertEquals(OWNER, owner.getEmail());
        verify(accounts, never()).save(any());
    }

    @Test
    @DisplayName("updateProfile / UTCID01 — persists account name and profile fields")
    void persistsProfile() {
        var request = profile(OWNER, "0965122005");

        var result = profiles.updateProfile(OWNER, request);

        assertEquals(request.getFullName(), result.getFullName());
        assertEquals(request.getPhone(), result.getPhone());
        assertEquals(request.getCitizenId(), result.getCitizenId());
        assertEquals(request.getAddress(), result.getAddress());
        assertEquals(request.getDateOfBirth().toString(), result.getDateOfBirth());
        verify(customers).save(argThat(customer -> customer.getAccount() == owner));
    }

    @Test
    @DisplayName("updateProfile / UTCID20 — updates the existing profile and keeps its own phone number")
    void updatesExistingProfile() {
        var existing = new Customer();
        existing.setAccount(owner);
        existing.setPhone("0965122005");
        when(customers.findByAccount(owner)).thenReturn(Optional.of(existing));
        when(customers.findAll(org.mockito.ArgumentMatchers.<Specification<Customer>>any()))
                .thenReturn(List.of(existing));
        var request = profile(OWNER, existing.getPhone());

        var result = profiles.updateProfile(OWNER, request);

        assertEquals(OWNER, result.getEmail());
        assertEquals(request.getFullName(), result.getFullName());
        assertEquals(request.getPhone(), result.getPhone());
        verify(accounts).save(owner);
        verify(customers).save(existing);
    }

    @ParameterizedTest(name = "createEmployee / {0} — stores the worker account with the expected role and password")
    @CsvSource(value = {"UTCID01,0965122004,Test123@,Test123@,ROLE_FARM_WORKER",
            "UTCID12,NA,Test123@,Test123@,ROLE_FARM_WORKER",
            "UTCID13,0965122004,NA,123456,ROLE_FARM_WORKER",
            "UTCID17,0320178265,Test123@,Test123@,ROLE_ACCOUNTANT"}, nullValues = "NA")
    void createsEmployee(String id, String phone, String password, String effectivePassword, String expectedRole) {
        var request = createRequest("new@example.test", phone, password, expectedRole);

        employees.createEmployee(request);

        verify(accounts).save(argThat(account -> account.getIsActive()
                && expectedRole.equals(account.getRole().getName())
                && encoder.matches(effectivePassword, account.getPassword())));
        verify(customers).save(argThat(customer -> java.util.Objects.equals(customer.getPhone(), phone)));
    }

    @Test
    @DisplayName("updateEmployee / UTCID13 — assigns the accountant role and deactivates the account")
    void savesRoleAndActiveStatus() {
        employees.updateEmployee(1L, updateRequest("worker@example.test", null, RoleNames.ACCOUNTANT, false));

        assertEquals(RoleNames.ACCOUNTANT, employee.getRole().getName());
        assertFalse(employee.getIsActive());
        verify(accounts).save(employee);
    }

    private static EmployeeCreateRequest createRequest(String email, String phone, String password, String role) {
        return EmployeeCreateRequest.builder().fullName("Nguyễn Văn A").email(email)
                .phone(phone).password(password).roleName(role).build();
    }

    private static EmployeeUpdateRequest updateRequest(String email, String phone, String role, boolean active) {
        return EmployeeUpdateRequest.builder().fullName("Nguyễn Văn B").email(email)
                .phone(phone).roleName(role).isActive(active).build();
    }

    private static UpdateProfileRequest profile(String email, String phone) {
        return new UpdateProfileRequest(email, "Nguyễn Văn B", null, phone, "001204000003",
                "Vĩnh Phúc", LocalDate.of(2001, 12, 5));
    }

    private static Role role(String name) {
        var role = new Role();
        role.setName(name);
        return role;
    }
}
