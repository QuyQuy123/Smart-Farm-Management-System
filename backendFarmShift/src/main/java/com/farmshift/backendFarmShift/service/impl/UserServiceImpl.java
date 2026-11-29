package com.farmshift.backendFarmShift.service.impl;

import com.farmshift.backendFarmShift.service.UserService;

import com.farmshift.backendFarmShift.dto.request.ChangePasswordRequest;
import com.farmshift.backendFarmShift.dto.request.UpdateProfileRequest;
import com.farmshift.backendFarmShift.dto.response.UserProfileResponse;
import com.farmshift.backendFarmShift.entity.Account;
import com.farmshift.backendFarmShift.entity.Customer;
import com.farmshift.backendFarmShift.exception.BadRequestException;
import com.farmshift.backendFarmShift.exception.ConflictException;
import com.farmshift.backendFarmShift.exception.ResourceNotFoundException;
import com.farmshift.backendFarmShift.repository.AccountRepository;
import com.farmshift.backendFarmShift.repository.CustomerRepository;
import com.farmshift.backendFarmShift.security.AccountAuthStateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private AccountAuthStateService accountAuthStateService;

    @Override
    @Transactional
    public void updateAvatar(String email, String avatarUrl) {
        Account account = getAccountByEmail(email);
        account.setAvatarUrl(avatarUrl);
        accountRepository.save(account);
        customerRepository.findByAccount(account).ifPresent(customer -> {
            customer.setAvatarUrl(avatarUrl);
            customerRepository.save(customer);
        });
    }

    public UserProfileResponse getUserProfile(String email) {
        Account account = getAccountByEmail(email);
        Optional<Customer> customerOpt = customerRepository.findByAccount(account);
        return mapToResponse(account, customerOpt.orElse(null));
    }

    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        Account account = getAccountByEmail(email);
        if (request.getEmail() != null && !request.getEmail().trim().equalsIgnoreCase(account.getEmail())) {
            if (account.getRole() == null || !com.farmshift.backendFarmShift.security.RoleNames.FARM_OWNER.equals(account.getRole().getName())) {
                throw new org.springframework.security.access.AccessDeniedException("Chỉ chủ trang trại được thay đổi email tài khoản.");
            }
            String newEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
            if (newEmail.isBlank()) throw new BadRequestException("Email không được để trống.");
            if (accountRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, account.getId())) {
                throw new com.farmshift.backendFarmShift.exception.ConflictException("Email đã được sử dụng.", "MSG47", "email");
            }
            String oldEmail = account.getEmail();
            account.setEmail(newEmail);
            if (accountAuthStateService != null) {
                accountAuthStateService.evictAndRevokeTokensIssuedBeforeNow(oldEmail);
            }
        }
        
        String normalizedPhone = request.getPhone() != null ? request.getPhone().trim() : null;
        if (normalizedPhone != null && !normalizedPhone.isEmpty()) {
            Long currentAccountId = account.getId();
            var existingWithPhone = customerRepository.findAll((root, query, cb) -> cb.equal(root.get("phone"), normalizedPhone));
            boolean conflict = existingWithPhone.stream()
                    .anyMatch(c -> c.getAccount() == null || !Objects.equals(c.getAccount().getId(), currentAccountId));
            if (conflict) {
                throw new ConflictException("Số điện thoại này đã được sử dụng. Vui lòng chọn số khác.", "MSG49", "phone");
            }
        }

        account.setFullName(request.getFullName().trim());
        if (request.getAvatarUrl() != null) {
            account.setAvatarUrl(request.getAvatarUrl().trim());
        }

        account = accountRepository.save(account);

        Customer customer = customerRepository.findByAccount(account).orElse(new Customer());
        customer.setAccount(account);
        customer.setFullName(account.getFullName());
        customer.setAvatarUrl(account.getAvatarUrl());
        
        if (normalizedPhone != null) customer.setPhone(normalizedPhone);
        if (request.getCitizenId() != null) customer.setCitizenId(request.getCitizenId().trim());
        if (request.getAddress() != null) customer.setAddress(request.getAddress().trim());
        
        if (request.getDateOfBirth() != null) {
            customer.setDateOfBirth(request.getDateOfBirth());
        }

        customerRepository.save(customer);

        log.info("Profile updated for user: {}", email);
        
        return mapToResponse(account, customer);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        if (request.getNewPassword() != null && request.getNewPassword().chars().anyMatch(Character::isWhitespace)) {
            throw new BadRequestException("Mật khẩu mới không được chứa khoảng trắng.");
        }
        Account account = getAccountByEmail(email);
        
        // Verify current password
        if (!passwordEncoder.matches(request.getCurrentPassword(), account.getPassword())) {
            log.warn("Failed password change attempt for user: {}", email);
            throw new BadRequestException("Mật khẩu hiện tại không chính xác.");
        }
        
        account.setPassword(passwordEncoder.encode(request.getNewPassword()));
        accountRepository.save(account);
        if (accountAuthStateService != null) {
            accountAuthStateService.evictAndRevokeTokensIssuedBeforeNow(account.getEmail());
        }
        log.info("Password changed successfully for user: {}", email);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<UserProfileResponse> getAllUsers() {
        java.util.List<Account> accounts = accountRepository.findAll();
        if (accounts.isEmpty()) {
            return java.util.List.of();
        }
        Map<Long, Customer> customersByAccountId = new HashMap<>();
        java.util.List<Customer> batched = customerRepository.findByAccountIn(accounts);
        if (batched != null) {
            for (Customer c : batched) {
                if (c != null && c.getAccount() != null) {
                    customersByAccountId.putIfAbsent(c.getAccount().getId(), c);
                }
            }
        }
        return accounts.stream().map(account -> {
            Customer customer = customersByAccountId.get(account.getId());
            return mapToResponse(account, customer);
        }).collect(java.util.stream.Collectors.toList());
    }

    private Account getAccountByEmail(String email) {
        return accountRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản với email: " + email));
    }

    private UserProfileResponse mapToResponse(Account account, Customer customer) {
        String roleName = (account.getRole() != null) ? account.getRole().getName() : "";
        
        UserProfileResponse response = UserProfileResponse.builder()
                .email(account.getEmail())
                .role(roleName)
                .fullName(account.getFullName())
                .avatarUrl(account.getAvatarUrl())
                .build();
                
        if (customer != null) {
            response.setPhone(customer.getPhone());
            response.setCitizenId(customer.getCitizenId());
            response.setAddress(customer.getAddress());
            response.setDateOfBirth(customer.getDateOfBirth() != null ? customer.getDateOfBirth().toString() : null);
        }
        
        return response;
    }
}
