package com.gzgs.health.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class BootstrapDataInitializer implements CommandLineRunner {
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final String initialPassword;

    public BootstrapDataInitializer(UserMapper userMapper, PasswordEncoder passwordEncoder,
                                    @Value("${admin.initial-password:}") String initialPassword) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.initialPassword = initialPassword == null ? "" : initialPassword.trim();
    }

    @Override
    public void run(String... args) {
        User admin = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, "admin"));
        if (admin != null) return;
        if (initialPassword.length() < 12) {
            throw new IllegalStateException("首次启动必须通过 ADMIN_INITIAL_PASSWORD 提供至少12位管理员初始密码");
        }
        admin = new User();
        admin.setUsername("admin");
        admin.setPassword(passwordEncoder.encode(initialPassword));
        admin.setNickname("系统管理员");
        admin.setGender("未设置");
        admin.setAge(0);
        admin.setHeight(BigDecimal.ZERO);
        admin.setWeight(BigDecimal.ZERO);
        admin.setBodyFat(BigDecimal.ZERO);
        admin.setActivityLevel("轻度活动");
        admin.setFitnessGoal("维持");
        admin.setDietaryPreferences("[]");
        admin.setAllergies("[]");
        admin.setFitnessPlan("[]");
        admin.setBodyMetricHistory("[]");
        admin.setRole("ADMIN");
        admin.setStatus(1);
        userMapper.insert(admin);
    }
}
