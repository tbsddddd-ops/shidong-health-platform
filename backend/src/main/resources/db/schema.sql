CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(100) NOT NULL,
    email VARCHAR(120),
    wechat_openid VARCHAR(64),
    wechat_unionid VARCHAR(64),
    token_version INT NOT NULL DEFAULT 0,
    nickname VARCHAR(50) NOT NULL,
    gender VARCHAR(10) DEFAULT '未设置',
    age INT DEFAULT 0,
    height DECIMAL(5,2) DEFAULT 0,
    weight DECIMAL(6,2) DEFAULT 0,
    body_fat DECIMAL(5,2) DEFAULT 0,
    activity_level VARCHAR(20) DEFAULT '轻度活动',
    fitness_goal VARCHAR(20) DEFAULT '维持',
    dietary_preferences JSON,
    allergies JSON,
    fitness_plan JSON,
    body_metric_history JSON,
    role VARCHAR(20) NOT NULL DEFAULT 'USER',
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_email (email),
    UNIQUE KEY uk_user_wechat_openid (wechat_openid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS food_dictionary (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    category VARCHAR(30) NOT NULL,
    cuisine VARCHAR(30) DEFAULT '通用',
    taste VARCHAR(30) DEFAULT '清淡',
    calories DECIMAL(8,2) NOT NULL DEFAULT 0,
    protein DECIMAL(8,2) NOT NULL DEFAULT 0,
    fat DECIMAL(8,2) NOT NULL DEFAULT 0,
    carbs DECIMAL(8,2) NOT NULL DEFAULT 0,
    fiber DECIMAL(8,2) NOT NULL DEFAULT 0,
    unit VARCHAR(20) NOT NULL DEFAULT '100克',
    suitable_goals JSON,
    is_template TINYINT NOT NULL DEFAULT 0,
    template_items JSON,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_food_category (category),
    INDEX idx_food_template (is_template)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS diet_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    food_id BIGINT,
    food_name VARCHAR(100) NOT NULL,
    meal_type VARCHAR(20) NOT NULL,
    quantity DECIMAL(8,2) NOT NULL,
    calories DECIMAL(8,2) NOT NULL DEFAULT 0,
    protein DECIMAL(8,2) NOT NULL DEFAULT 0,
    fat DECIMAL(8,2) NOT NULL DEFAULT 0,
    carbs DECIMAL(8,2) NOT NULL DEFAULT 0,
    record_date DATE NOT NULL,
    is_training_day TINYINT NOT NULL DEFAULT 0,
    remark VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_diet_user_date (user_id, record_date),
    INDEX idx_diet_food (food_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS exercise_dictionary (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    type VARCHAR(30) NOT NULL,
    intensity_level INT NOT NULL DEFAULT 1,
    met_value DECIMAL(5,2) NOT NULL,
    suitable_goals JSON,
    status TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_exercise_type (type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS fitness_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    exercise_id BIGINT,
    exercise_name VARCHAR(100) NOT NULL,
    duration_minutes INT NOT NULL,
    intensity_level INT NOT NULL,
    calories_burned DECIMAL(8,2) NOT NULL DEFAULT 0,
    rpe INT NOT NULL,
    muscle_soreness INT NOT NULL,
    sleep_hours DECIMAL(4,1),
    emotion_tags JSON,
    record_date DATE NOT NULL,
    is_recovery_day TINYINT NOT NULL DEFAULT 0,
    plan_snapshot JSON,
    remark VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_fitness_user_date (user_id, record_date),
    INDEX idx_fitness_exercise (exercise_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS community_post (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    content VARCHAR(1000) NOT NULL,
    comments JSON,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    audit_remark VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_post_status (status),
    INDEX idx_post_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS email_verification_code (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    email VARCHAR(120) NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    code_hash CHAR(64) NOT NULL,
    expires_at DATETIME NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    consumed TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_email_code_lookup (email, purpose, consumed, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ai_usage (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    request_type VARCHAR(30) NOT NULL,
    model VARCHAR(80) NOT NULL,
    usage_date DATE NOT NULL,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    estimated_cost DECIMAL(14,6) NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ai_usage_request (request_id),
    INDEX idx_ai_usage_user_date (user_id, usage_date),
    INDEX idx_ai_usage_date (usage_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ai_budget_month (
    month_key CHAR(7) PRIMARY KEY,
    spent DECIMAL(14,6) NOT NULL DEFAULT 0,
    reserved DECIMAL(14,6) NOT NULL DEFAULT 0,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS community_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    post_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    reason VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    handled_by BIGINT,
    handled_at DATETIME,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_report_status (status),
    INDEX idx_report_post (post_id),
    UNIQUE KEY uk_report_post_reporter (post_id, reporter_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
