package com.gzgs.health.user.service;

import com.gzgs.health.common.BusinessException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class EmailCodeService {
    private static final int EXPIRE_MINUTES = 10;
    private static final int RESEND_SECONDS = 60;
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public EmailCodeService(JdbcTemplate jdbcTemplate, ObjectProvider<JavaMailSender> mailSenderProvider,
                            @Value("${mail.from:}") String fromAddress) {
        this.jdbcTemplate = jdbcTemplate;
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress == null ? "" : fromAddress.trim();
    }

    @Transactional
    public void sendCode(String rawEmail, String purpose) {
        String email = normalizeEmail(rawEmail);
        String normalizedPurpose = normalizePurpose(purpose);
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromAddress.isEmpty()) {
            throw new BusinessException(503, "邮件服务尚未配置，请联系管理员");
        }
        List<Timestamp> recent = jdbcTemplate.query(
                "SELECT created_at FROM email_verification_code WHERE email = ? AND purpose = ? ORDER BY id DESC LIMIT 1",
                (rs, rowNum) -> rs.getTimestamp(1), email, normalizedPurpose);
        if (!recent.isEmpty() && recent.get(0).after(Timestamp.valueOf(LocalDateTime.now().minusSeconds(RESEND_SECONDS)))) {
            throw new BusinessException(429, "验证码发送过于频繁，请稍后再试");
        }
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1000000));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("食动验证码");
        message.setText("你的食动验证码是 " + code + "，10 分钟内有效。请勿转发给他人。");
        try {
            mailSender.send(message);
        } catch (Exception exception) {
            throw new BusinessException(503, "验证码邮件发送失败，请稍后再试");
        }
        jdbcTemplate.update("UPDATE email_verification_code SET consumed = 1 WHERE email = ? AND purpose = ? AND consumed = 0",
                email, normalizedPurpose);
        jdbcTemplate.update("INSERT INTO email_verification_code(email, purpose, code_hash, expires_at) VALUES (?, ?, ?, ?)",
                email, normalizedPurpose, hash(email + ":" + normalizedPurpose + ":" + code),
                Timestamp.valueOf(LocalDateTime.now().plusMinutes(EXPIRE_MINUTES)));
    }

    @Transactional
    public void verifyAndConsume(String rawEmail, String purpose, String code) {
        String email = normalizeEmail(rawEmail);
        String normalizedPurpose = normalizePurpose(purpose);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, code_hash, expires_at, attempts FROM email_verification_code "
                        + "WHERE email = ? AND purpose = ? AND consumed = 0 ORDER BY id DESC LIMIT 1",
                email, normalizedPurpose);
        if (rows.isEmpty()) throw new BusinessException("验证码不存在或已失效");
        Map<String, Object> row = rows.get(0);
        long id = ((Number) row.get("id")).longValue();
        int attempts = ((Number) row.get("attempts")).intValue();
        LocalDateTime expiresAt = ((Timestamp) row.get("expires_at")).toLocalDateTime();
        if (attempts >= MAX_ATTEMPTS || expiresAt.isBefore(LocalDateTime.now())) {
            jdbcTemplate.update("UPDATE email_verification_code SET consumed = 1 WHERE id = ?", id);
            throw new BusinessException("验证码已过期，请重新获取");
        }
        String expected = hash(email + ":" + normalizedPurpose + ":" + String.valueOf(code).trim());
        if (!expected.equals(String.valueOf(row.get("code_hash")))) {
            jdbcTemplate.update("UPDATE email_verification_code SET attempts = attempts + 1 WHERE id = ?", id);
            throw new BusinessException("验证码不正确");
        }
        jdbcTemplate.update("UPDATE email_verification_code SET consumed = 1 WHERE id = ?", id);
    }

    public String normalizeEmail(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 120 || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BusinessException("邮箱格式不正确");
        }
        return email;
    }

    public String normalizePurpose(String purpose) {
        String value = purpose == null ? "" : purpose.trim().toUpperCase(Locale.ROOT);
        if (!"RESET_PASSWORD".equals(value) && !"BIND_EMAIL".equals(value)) {
            throw new BusinessException("验证码用途不合法");
        }
        return value;
    }

    private String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : digest) builder.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("无法生成验证码摘要", exception);
        }
    }
}
