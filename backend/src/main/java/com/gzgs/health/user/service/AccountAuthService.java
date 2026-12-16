package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.security.JwtUtil;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AccountAuthService {
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final WechatAuthClient wechatAuthClient;
    private final EmailCodeService emailCodeService;

    public AccountAuthService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtUtil jwtUtil,
                              WechatAuthClient wechatAuthClient, EmailCodeService emailCodeService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.wechatAuthClient = wechatAuthClient;
        this.emailCodeService = emailCodeService;
    }

    @Transactional
    public Map<String, Object> loginWithWechat(UserRequests.WechatLoginRequest request) {
        WechatAuthClient.Session session = wechatAuthClient.exchange(request.getCode());
        User user = findByOpenid(session.getOpenid());
        if (user == null) {
            user = newWechatUser(session, request.getNickname());
            try {
                userMapper.insert(user);
            } catch (DuplicateKeyException exception) {
                user = findByOpenid(session.getOpenid());
                if (user == null) throw new BusinessException("微信账号绑定冲突，请重试");
            }
        }
        return session(user);
    }

    public void sendResetCode(String email) {
        String normalized = emailCodeService.normalizeEmail(email);
        if (findByEmail(normalized) == null) throw new BusinessException("该邮箱未绑定账号");
        emailCodeService.sendCode(normalized, "RESET_PASSWORD");
    }

    @Transactional
    public void resetPassword(UserRequests.ResetPasswordRequest request) {
        String email = emailCodeService.normalizeEmail(request.getEmail());
        User user = findByEmail(email);
        if (user == null) throw new BusinessException("该邮箱未绑定账号");
        emailCodeService.verifyAndConsume(email, "RESET_PASSWORD", request.getCode());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion((user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1);
        userMapper.updateById(user);
    }

    @Transactional
    public User bindWechat(Long userId, UserRequests.BindWechatRequest request) {
        User current = userMapper.selectById(userId);
        if (current == null) throw new BusinessException(404, "用户不存在");
        WechatAuthClient.Session session = wechatAuthClient.exchange(request.getCode());
        User owner = findByOpenid(session.getOpenid());
        if (owner != null && !owner.getId().equals(userId)) {
            throw new BusinessException("该微信已绑定其他账号");
        }
        if (current.getWechatOpenid() != null && !current.getWechatOpenid().equals(session.getOpenid())) {
            throw new BusinessException("当前账号已绑定其他微信");
        }
        current.setWechatOpenid(session.getOpenid());
        current.setWechatUnionid(session.getUnionid());
        try {
            userMapper.updateById(current);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("该微信已绑定其他账号");
        }
        return current;
    }

    public void sendBindEmailCode(Long userId, String email) {
        String normalized = emailCodeService.normalizeEmail(email);
        User owner = findByEmail(normalized);
        if (owner != null && !owner.getId().equals(userId)) throw new BusinessException("该邮箱已被其他账号使用");
        emailCodeService.sendCode(normalized, "BIND_EMAIL");
    }

    @Transactional
    public User bindEmail(Long userId, UserRequests.BindEmailRequest request) {
        String email = emailCodeService.normalizeEmail(request.getEmail());
        User owner = findByEmail(email);
        if (owner != null && !owner.getId().equals(userId)) throw new BusinessException("该邮箱已被其他账号使用");
        emailCodeService.verifyAndConsume(email, "BIND_EMAIL", request.getCode());
        User user = userMapper.selectById(userId);
        if (user == null) throw new BusinessException(404, "用户不存在");
        user.setEmail(email);
        userMapper.updateById(user);
        return user;
    }

    private User findByOpenid(String openid) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getWechatOpenid, openid));
    }

    private User findByEmail(String email) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getEmail, email));
    }

    private User newWechatUser(WechatAuthClient.Session session, String nickname) {
        User user = new User();
        user.setUsername("wx_" + digest(session.getOpenid()).substring(0, 24));
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setWechatOpenid(session.getOpenid());
        user.setWechatUnionid(session.getUnionid());
        user.setTokenVersion(0);
        String name = nickname == null ? "" : nickname.trim();
        user.setNickname(name.isEmpty() ? "微信用户" : name);
        user.setGender("未设置");
        user.setAge(0);
        user.setHeight(BigDecimal.ZERO);
        user.setWeight(BigDecimal.ZERO);
        user.setBodyFat(BigDecimal.ZERO);
        user.setActivityLevel("轻度活动");
        user.setFitnessGoal("维持");
        user.setDietaryPreferences("[]");
        user.setAllergies("[]");
        user.setFitnessPlan("[]");
        user.setBodyMetricHistory("[]");
        user.setRole("USER");
        user.setStatus(1);
        return user;
    }

    private Map<String, Object> session(User user) {
        if (user.getStatus() == null || user.getStatus() != 1) throw new BusinessException(403, "账号已被停用");
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("token", jwtUtil.generateToken(user));
        result.put("user", user);
        return result;
    }

    private String digest(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : bytes) builder.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("无法生成微信账号标识", exception);
        }
    }
}
