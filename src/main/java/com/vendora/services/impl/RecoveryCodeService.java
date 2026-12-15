package com.vendora.services.impl;

import com.vendora.entities.RecoveryCode;
import com.vendora.entities.User;
import com.vendora.repositories.RecoveryCodeRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class RecoveryCodeService {

    static final int CODE_COUNT = 10;
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RecoveryCodeRepository repository;
    private final PasswordEncoder passwordEncoder;

    /** Replaces all codes of the user; the plain codes are returned once and never stored. */
    public List<String> regenerate(User user) {
        repository.deleteAllByUser(user);
        Set<String> codes = new HashSet<>();
        List<String> ordered = new ArrayList<>();
        while (ordered.size() < CODE_COUNT) {
            String code = randomCode();
            if (codes.add(code)) {
                ordered.add(code);
            }
        }
        List<RecoveryCode> rows = new ArrayList<>();
        for (String code : ordered) {
            RecoveryCode row = new RecoveryCode();
            row.setUser(user);
            row.setCodeHash(passwordEncoder.encode(code));
            rows.add(row);
        }
        repository.saveAll(rows);
        return ordered;
    }

    public boolean consume(User user, String raw) {
        String code = normalise(raw);
        if (code == null) {
            return false;
        }
        for (RecoveryCode row : repository.findByUserAndUsedAtIsNull(user)) {
            if (passwordEncoder.matches(code, row.getCodeHash())) {
                return repository.markUsed(row.getId(), LocalDateTime.now()) == 1;
            }
        }
        return false;
    }

    public int remaining(User user) {
        return (int) repository.countByUserAndUsedAtIsNull(user);
    }

    public void deleteAll(User user) {
        repository.deleteAllByUser(user);
    }

    /** trim, lowercase, drop spaces and dash, then re-insert the dash: canonical {@code xxxx-xxxx}; null if not 8 chars. */
    static String normalise(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("[\\s-]", "");
        return s.length() == 8 ? s.substring(0, 4) + "-" + s.substring(4) : null;
    }

    private static String randomCode() {
        StringBuilder sb = new StringBuilder(9);
        for (int i = 0; i < 8; i++) {
            if (i == 4) {
                sb.append('-');
            }
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
