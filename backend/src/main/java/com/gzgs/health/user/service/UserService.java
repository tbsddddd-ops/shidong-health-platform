package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.security.JwtUtil;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.entity.UserRequests;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserService {
    private static final int LEGACY_USER_LIMIT = 200;
    private static final int MAX_PAGE_SIZE = 50;

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    @Transactional
    public User register(UserRequests.RegisterRequest request) {
        if (request.getUsername() == null || request.getUsername().trim().length() < 3) {
            throw new BusinessException("用户名至少3个字符");
        }
        if (request.getPassword() == null || request.getPassword().length() < 6) {
            throw new BusinessException("密码至少6个字符");
        }
        String username = request.getUsername().trim();
        if (findByUsername(username) != null) {
            throw new BusinessException("用户名已存在");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname() == null || request.getNickname().trim().isEmpty()
                ? username : request.getNickname().trim());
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
        userMapper.insert(user);
        return user;
    }

    public Map<String, Object> login(UserRequests.LoginRequest request) {
        User user = findByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(401, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已被停用");
        }
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("token", jwtUtil.generateToken(user));
        result.put("user", user);
        return result;
    }

    public User getRequiredUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        return user;
    }

    public User findByUsername(String username) {
        if (username == null) {
            return null;
        }
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username.trim()));
    }

    @Transactional
    public User updateProfile(Long userId, UserRequests.ProfileRequest request) {
        User current = getRequiredUser(userId);
        BigDecimal oldWeight = current.getWeight();
        BigDecimal oldBodyFat = current.getBodyFat();
        if (request.getNickname() != null) current.setNickname(request.getNickname().trim());
        if (request.getGender() != null) current.setGender(request.getGender());
        if (request.getAge() != null) current.setAge(request.getAge());
        if (request.getHeight() != null) current.setHeight(request.getHeight());
        if (request.getWeight() != null) current.setWeight(request.getWeight());
        if (request.getBodyFat() != null) current.setBodyFat(request.getBodyFat());
        if (request.getActivityLevel() != null) current.setActivityLevel(request.getActivityLevel());
        if (request.getFitnessGoal() != null) current.setFitnessGoal(request.getFitnessGoal());
        current.setDietaryPreferences(JsonUtils.toJson(request.getDietaryPreferences()));
        current.setAllergies(JsonUtils.toJson(request.getAllergies()));

        boolean metricChanged = !same(oldWeight, current.getWeight()) || !same(oldBodyFat, current.getBodyFat());
        if (metricChanged) {
            appendBodyMetric(current);
        }
        userMapper.updateById(current);
        return current;
    }

    @Transactional
    public void recordDailyMetric(Long userId) {
        User current = getRequiredUser(userId);
        List<Map<String, Object>> history = JsonUtils.read(current.getBodyMetricHistory(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
        String today = LocalDate.now().toString();
        for (int index = history.size() - 1; index >= 0; index--) {
            if (today.equals(String.valueOf(history.get(index).get("date")))) return;
        }
        appendBodyMetric(current);
        userMapper.updateById(current);
    }

    public List<User> listUsers(String keyword) {
        LambdaQueryWrapper<User> wrapper = userQuery(keyword).last("LIMIT " + LEGACY_USER_LIMIT);
        List<User> users = userMapper.selectList(wrapper);
        users.forEach(user -> user.setPassword(null));
        return users;
    }

    public Map<String, Object> listUsersPage(String keyword, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(MAX_PAGE_SIZE, pageSize));
        Page<User> result = userMapper.selectPage(new Page<User>(safePage, safeSize), userQuery(keyword));
        result.getRecords().forEach(user -> user.setPassword(null));
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("records", result.getRecords());
        response.put("total", result.getTotal());
        response.put("page", safePage);
        response.put("pageSize", safeSize);
        response.put("pages", result.getPages());
        return response;
    }

    @Transactional
    public void setStatus(Long userId, Integer status) {
        User user = getRequiredUser(userId);
        if (user.getId().equals(1L) && status != null && status != 1) {
            throw new BusinessException("初始管理员账号不能停用");
        }
        user.setStatus(status == null ? 1 : status);
        userMapper.updateById(user);
    }

    private void appendBodyMetric(User user) {
        List<Map<String, Object>> history = JsonUtils.read(user.getBodyMetricHistory(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
        Map<String, Object> metric = new HashMap<String, Object>();
        metric.put("date", LocalDate.now().toString());
        metric.put("weight", user.getWeight());
        metric.put("bodyFat", user.getBodyFat());
        history.add(metric);
        if (history.size() > 120) {
            history = new ArrayList<Map<String, Object>>(history.subList(history.size() - 120, history.size()));
        }
        user.setBodyMetricHistory(JsonUtils.toJson(history));
    }

    private boolean same(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) return left == right;
        return left.compareTo(right) == 0;
    }

    private LambdaQueryWrapper<User> userQuery(String keyword) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>().orderByDesc(User::getCreatedAt);
        if (keyword != null && !keyword.trim().isEmpty()) {
            String value = keyword.trim();
            wrapper.and(query -> query.like(User::getUsername, value).or().like(User::getNickname, value));
        }
        return wrapper;
    }
}
