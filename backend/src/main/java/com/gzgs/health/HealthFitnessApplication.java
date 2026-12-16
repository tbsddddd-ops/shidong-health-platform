package com.gzgs.health;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan({
        "com.gzgs.health.user.mapper",
        "com.gzgs.health.diet.mapper",
        "com.gzgs.health.fitness.mapper",
        "com.gzgs.health.recommendation.mapper"
})
public class HealthFitnessApplication {
    public static void main(String[] args) {
        SpringApplication.run(HealthFitnessApplication.class, args);
    }
}
