package com.banking.accountservice.service;

import com.banking.accountservice.dto.AccountResponse;
import com.banking.accountservice.dto.CreateAccountRequest;
import com.banking.accountservice.entity.Account;
import com.banking.accountservice.entity.AccountStatus;
import com.banking.accountservice.entity.AccountType;
import com.banking.accountservice.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Random;

@Service
@Slf4j
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private static SecureRandom secureRandom = new SecureRandom();

    public AccountResponse createAccount(CreateAccountRequest request) {
        log.info("Creating account with request {}", request.getEmail());

        if(accountRepository.existsByEmail(request.getEmail())){
            throw new RuntimeException("account already exists for email " + request.getEmail());
        }

        Account account = new Account();
        account.setAccountHolderName(request.getAccountNumber());
        account.setEmail(request.getEmail());
        account.setPhone(request.getPhoneNumber());
        account.setAccountType(request.getAccountType());
        account.setStatus(AccountStatus.ACTIVE);
        account.setBalance(request.getInitialDeposit());
        account.setAccountNumber(generateAccountNumber());
        account.setDailyTransactionalLimit(
                request.getAccountType() == AccountType.SAVINGS ? new BigDecimal("100000") : new BigDecimal("500000")
        );

        Account savedAccount = accountRepository.save(account);
        log.info("Saved account {}", savedAccount.getAccountNumber());

        return mapToResponse(savedAccount);
    }

    /**
     * Get account by account number
     * @param accountNumber
     * @return
     */


    public AccountResponse getAccount(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("account not found for account number " + accountNumber));

        return  mapToResponse(account);
    }

    public BigDecimal getBalance(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("account not found for account number " + accountNumber));

        return  account.getBalance();
    }

    /**
     * Block accont - called by fraud detection by Kafka
     * @param accountNumber
     */

    public void blockAccount(String accountNumber) {
        log.info("Blocking account {}", accountNumber);
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("account not found for account number " + accountNumber));

        account.setStatus(AccountStatus.BLOCKED);
        accountRepository.save(account);
        log.info("Blocked account {}", accountNumber);

    }

    /**
     * Deduct balance from sender account
     * called by transaction service
     */

    public void deductBalance(String accountNumber, BigDecimal amount) {
        log.info("Deducting balance {} from account {}", amount, accountNumber);

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("account not found for account number " + accountNumber));

        if(account.getStatus() != AccountStatus.ACTIVE){
            throw new RuntimeException("account status not active for account number " + accountNumber);
        }

        if(account.getBalance().compareTo(amount) < 0){
            throw new RuntimeException("account balance not enough for account number " + accountNumber);
        }

        account.setBalance(account.getBalance().subtract(amount));
        accountRepository.save(account);

        log.info("Balance Updated. New balance {}", account.getBalance());
    }

    /**
     * Credit balance
     * Called by Transaction Service via kafka
     * @param accountNumber
     * @param amount
     */

    public void creditBalance(String accountNumber, BigDecimal amount) {
        log.info("Credit balance {}", amount);

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new RuntimeException("account not found for account number " + accountNumber));

        account.setBalance(account.getBalance().add(amount));
        accountRepository.save(account);

        log.info("Credit balance updated. New balance {}", account.getBalance());
    }


    private String generateAccountNumber() {

        String accountNumber;

        do{
            long number = secureRandom.nextLong(1_000_000_000_000L);
            accountNumber = String.format("%012d", number);
        }while(accountRepository.existsByAccountNumber(accountNumber));

        return accountNumber;

    }

    private AccountResponse mapToResponse(Account account){
        AccountResponse response = new AccountResponse();
        response.setId(account.getId());
        response.setAccountNumber(account.getAccountNumber());
        response.setAccountHolderName(account.getAccountHolderName());
        response.setEmail(account.getEmail());
        response.setPhone(account.getPhone());
        response.setAccountType(account.getAccountType());
        response.setStatus(account.getStatus());
        response.setBalance(account.getBalance());
        response.setDailyTransactionalLimit(account.getDailyTransactionalLimit());
        response.setCreatedAt(account.getCreatedAt());

        return response;
    }






}
