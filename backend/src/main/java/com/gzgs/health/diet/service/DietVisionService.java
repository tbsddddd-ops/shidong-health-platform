package com.gzgs.health.diet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.DietRequests;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.recommendation.rag.LlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 拍照识图：把用户拍摄的食物照片交给多模态模型识别，识别出的食物名按食物字典匹配后直接写入饮食记录。
 * 模型只负责“是什么食物、大约多少克”，热量与三大营养素仍由本地食物字典与用量核算，保证与手工录入同源。
 * 未配置视觉模型、调用失败或解析失败时不写库，返回可读提示，由小程序端降级为从食物库手动挑选。
 */
@Service
public class DietVisionService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DietVisionService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> MEAL_TYPES = Arrays.asList("早餐", "午餐", "晚餐", "加餐");
    /** base64 字符上限，约合 6.5MB 原图，超过后直接拒绝，避免请求体拖垮服务 */
    private static final int MAX_IMAGE_CHARS = 9000000;
    private static final int MAX_RECOGNIZED_ITEMS = 12;
    private static final BigDecimal DEFAULT_GRAMS = new BigDecimal("100");
    private static final BigDecimal MIN_GRAMS = new BigDecimal("5");
    private static final BigDecimal MAX_GRAMS = new BigDecimal("2000");
    private static final String RECORD_REMARK = "AI 识图记录";
    private static final String SOURCE_MODEL = "大语言模型视觉识别";
    private static final String SOURCE_UNAVAILABLE = "未配置视觉识别模型";
    /** 图片未通过格式校验时的来源标记，用于把“照片本身有问题”和“模型不可用”区分开 */
    private static final String SOURCE_INVALID_IMAGE = "照片无法识别";
    /** 图片解码后的最小字节数；低于该值说明内容为空或已被截断，不发送给视觉模型 */
    private static final int MIN_IMAGE_BYTES = 128;

    private static final String SYSTEM_PROMPT =
            "你是食物照片识别器，只输出一个 JSON 数组，不要输出解释文字或代码块标记。\n"
            + "数组元素形如 {\"foodName\":\"米饭\",\"grams\":150}。\n"
            + "foodName 使用中国大陆常见食物通用名，2~6 个字，例如 米饭、鸡胸肉、清炒西兰花、全脂牛奶；\n"
            + "grams 是画面中该食物可食部分的估算克数，取值范围 5~2000 的整数，无法判断时给 100。\n"
            + "画面里有多种食物时逐一列出；只识别真实可见的食物，不要编造；画面中没有食物时返回 []。";

    private final LlmClient llmClient;
    private final DietService dietService;
    private final FoodDictionaryMapper foodMapper;

    public DietVisionService(LlmClient llmClient, DietService dietService, FoodDictionaryMapper foodMapper) {
        this.llmClient = llmClient;
        this.dietService = dietService;
        this.foodMapper = foodMapper;
    }

    public Map<String, Object> analyze(Long userId, DietRequests.VisionRequest request) {
        if (request == null || request.getImage() == null || request.getImage().trim().isEmpty()) {
            throw new BusinessException("请先拍摄食物照片");
        }
        String image = request.getImage().trim();
        if (image.length() > MAX_IMAGE_CHARS) {
            throw new BusinessException("照片体积过大，请重新拍摄或压缩后再试");
        }
        LocalDate date = request.getRecordDate() == null ? LocalDate.now() : request.getRecordDate();
        String mealType = resolveMealType(request.getMealType());

        String imageProblem = imageProblem(image);
        if (imageProblem != null) {
            LOGGER.info("拍照识图请求的图片未通过校验：{}", imageProblem);
            return result(false, llmClient.visionModel(), SOURCE_INVALID_IMAGE, date, mealType, emptyItems(),
                    new ArrayList<String>(), new ArrayList<DietRecord>(),
                    imageProblem + "，请重新拍摄；也可以从食物库中手动挑选食物并填写克数完成记录。");
        }

        if (!llmClient.available()) {
            LOGGER.info("拍照识图请求未配置视觉识别模型，返回降级提示");
            return result(false, null, SOURCE_UNAVAILABLE, date, mealType, emptyItems(),
                    new ArrayList<String>(), new ArrayList<DietRecord>(),
                    "当前没有配置可用的视觉识别模型，照片无法自动识别。可以从食物库中手动挑选食物并填写克数完成记录。");
        }

        String raw = llmClient.vision(SYSTEM_PROMPT, userPrompt(mealType), image, request.getMediaType());
        if (raw == null) {
            return result(false, llmClient.visionModel(), SOURCE_MODEL, date, mealType, emptyItems(),
                    new ArrayList<String>(), new ArrayList<DietRecord>(),
                    "视觉识别服务暂时不可用，请稍后重试，或从食物库中手动挑选食物完成记录。");
        }

        List<Map<String, Object>> recognized = parseFoods(raw);
        if (recognized.isEmpty()) {
            return result(true, llmClient.visionModel(), SOURCE_MODEL, date, mealType, emptyItems(),
                    new ArrayList<String>(), new ArrayList<DietRecord>(),
                    "照片里没有识别到明确的食物，请把餐盘放平、让食物填满辅助框后重拍，或从食物库手动挑选。");
        }

        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        List<String> unmatched = new ArrayList<String>();
        List<DietRecord> records = new ArrayList<DietRecord>();
        for (Map<String, Object> candidate : recognized) {
            String foodName = text(candidate.get("foodName"));
            BigDecimal grams = grams(candidate.get("grams"));
            FoodDictionary food = matchFood(foodName);
            if (food == null) {
                unmatched.add(foodName);
                items.add(item(foodName, false, null, grams, null, null));
                continue;
            }
            DietRecord saved = dietService.add(userId, recordRequest(food.getId(), grams, mealType, date));
            records.add(saved);
            items.add(item(foodName, true, food, grams, saved, null));
        }

        return result(true, llmClient.visionModel(), SOURCE_MODEL, date, mealType, items, unmatched, records,
                message(mealType, items, unmatched, records.size()));
    }

    private Map<String, Object> result(boolean available, String model, String source, LocalDate date,
                                       String mealType, List<Map<String, Object>> items, List<String> unmatched,
                                       List<DietRecord> records, String message) {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("available", available);
        data.put("model", model);
        data.put("source", source);
        data.put("mealType", mealType);
        data.put("recordDate", date);
        data.put("items", items);
        data.put("unmatched", unmatched);
        data.put("records", records);
        data.put("message", message);
        return data;
    }

    private Map<String, Object> item(String foodName, boolean matched, FoodDictionary food, BigDecimal grams,
                                     DietRecord saved, String note) {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("foodName", matched && food != null ? food.getName() : foodName);
        item.put("matched", matched);
        item.put("foodId", food == null ? null : food.getId());
        item.put("unit", matched && food != null && food.getUnit() != null ? food.getUnit() : "克");
        item.put("grams", grams);
        item.put("recordId", saved == null ? null : saved.getId());
        item.put("calories", saved == null ? null : saved.getCalories());
        item.put("protein", saved == null ? null : saved.getProtein());
        item.put("fat", saved == null ? null : saved.getFat());
        item.put("carbs", saved == null ? null : saved.getCarbs());
        item.put("note", note);
        return item;
    }

    private List<Map<String, Object>> emptyItems() {
        return new ArrayList<Map<String, Object>>();
    }

    private DietRequests.RecordRequest recordRequest(Long foodId, BigDecimal grams, String mealType, LocalDate date) {
        DietRequests.RecordRequest record = new DietRequests.RecordRequest();
        record.setFoodId(foodId);
        record.setQuantity(grams);
        record.setMealType(mealType);
        record.setRecordDate(date);
        record.setRemark(RECORD_REMARK);
        return record;
    }

    /** 先用识别原文在食物库里精确匹配，再去掉括号里的补充说明重试，最后退化为包含匹配。 */
    private FoodDictionary matchFood(String foodName) {
        String keyword = sanitize(foodName);
        if (keyword.isEmpty()) {
            return null;
        }
        FoodDictionary exact = query(keyword, true);
        if (exact != null) {
            return exact;
        }
        String simplified = sanitize(keyword.replaceAll("[\\(（\\[【].*?[\\)）\\]】]", ""));
        if (!simplified.isEmpty() && !simplified.equals(keyword)) {
            FoodDictionary stripped = query(simplified, true);
            if (stripped != null) {
                return stripped;
            }
        }
        return query(keyword, false);
    }

    private FoodDictionary query(String keyword, boolean exact) {
        LambdaQueryWrapper<FoodDictionary> wrapper = new LambdaQueryWrapper<FoodDictionary>()
                .eq(FoodDictionary::getStatus, 1)
                .eq(FoodDictionary::getIsTemplate, 0);
        if (exact) {
            wrapper.eq(FoodDictionary::getName, keyword);
        } else {
            wrapper.like(FoodDictionary::getName, keyword).orderByAsc(FoodDictionary::getName);
        }
        return foodMapper.selectOne(wrapper.last("LIMIT 1"));
    }

    /** 去掉 like 通配符与空白，避免模型给出的名称把查询变成全表扫描的宽匹配。 */
    private String sanitize(String value) {
        String text = text(value);
        return text.replace("%", "").replace("_", "").replace(" ", "").trim();
    }

    /**
     * 校验上传的图片：必须是可解码的 base64，且头部字节匹配 jpeg / png / gif / webp 之一。
     * 拍摄失败、压缩后内容为空或已被截断的照片在这里被拦下，避免把无效内容发给视觉模型后白等一次调用，
     * 也让小程序端拿到「照片有问题」而不是「服务暂时不可用」的提示。
     */
    private String imageProblem(String image) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(image);
        } catch (IllegalArgumentException exception) {
            return "照片内容不完整，不是有效的图片";
        }
        if (bytes.length < MIN_IMAGE_BYTES) {
            return "照片内容过小，可能没有拍摄成功";
        }
        return isSupportedImage(bytes) ? null : "照片格式不受支持，仅支持 jpeg、png、gif、webp";
    }

    private boolean isSupportedImage(byte[] bytes) {
        if (startsWith(bytes, new int[] { 0xFF, 0xD8, 0xFF })) {
            return true;
        }
        if (startsWith(bytes, new int[] { 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A })) {
            return true;
        }
        if (startsWith(bytes, new int[] { 0x47, 0x49, 0x46, 0x38 })) {
            return true;
        }
        // webp：RIFF????WEBP，中间四个字节是文件长度
        return startsWith(bytes, new int[] { 0x52, 0x49, 0x46, 0x46 })
                && bytes.length >= 12
                && (bytes[8] & 0xFF) == 0x57 && (bytes[9] & 0xFF) == 0x45
                && (bytes[10] & 0xFF) == 0x42 && (bytes[11] & 0xFF) == 0x50;
    }

    private boolean startsWith(byte[] bytes, int[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if ((bytes[index] & 0xFF) != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    /** 解析模型返回：允许代码块围栏与前后解释文字，只截取第一个完整 JSON 数组。 */
    private List<Map<String, Object>> parseFoods(String raw) {
        List<Map<String, Object>> foods = new ArrayList<Map<String, Object>>();
        int start = raw.indexOf('[');
        int end = raw.lastIndexOf(']');
        if (start < 0 || end <= start) {
            LOGGER.warn("视觉识别结果不包含 JSON 数组：{}", truncate(raw));
            return foods;
        }
        try {
            JsonNode root = MAPPER.readTree(raw.substring(start, end + 1));
            if (!root.isArray()) {
                return foods;
            }
            Set<String> seen = new LinkedHashSet<String>();
            for (JsonNode node : root) {
                String foodName = text(node.path("foodName").asText(null));
                if (foodName.isEmpty() || !seen.add(foodName)) {
                    continue;
                }
                Map<String, Object> food = new LinkedHashMap<String, Object>();
                food.put("foodName", foodName);
                food.put("grams", node.hasNonNull("grams") ? node.path("grams").asText() : "");
                foods.add(food);
                if (foods.size() >= MAX_RECOGNIZED_ITEMS) {
                    break;
                }
            }
        } catch (Exception exception) {
            LOGGER.warn("视觉识别结果解析失败：{}", exception.getMessage());
            return new ArrayList<Map<String, Object>>();
        }
        return foods;
    }

    private BigDecimal grams(Object value) {
        BigDecimal grams = null;
        String text = text(value);
        if (!text.isEmpty()) {
            try {
                grams = new BigDecimal(text).setScale(0, RoundingMode.HALF_UP);
            } catch (NumberFormatException exception) {
                grams = null;
            }
        }
        if (grams == null || grams.compareTo(MIN_GRAMS) < 0) {
            return DEFAULT_GRAMS;
        }
        return grams.compareTo(MAX_GRAMS) > 0 ? MAX_GRAMS : grams;
    }

    private String message(String mealType, List<Map<String, Object>> items, List<String> unmatched, int saved) {
        StringBuilder builder = new StringBuilder();
        if (saved > 0) {
            builder.append("识别到 ").append(items.size()).append(" 种食物，已写入「").append(mealType).append("」记录 ")
                    .append(saved).append(" 条。");
        } else {
            builder.append("识别到 ").append(items.size()).append(" 种食物，但都不在食物库中，未写入记录。");
        }
        if (!unmatched.isEmpty()) {
            builder.append("其中 ").append(String.join("、", unmatched)).append(" 未在食物库中找到，可从食物库手动挑选后补充。");
        }
        return builder.toString();
    }

    private String userPrompt(String mealType) {
        return "这是用户「" + mealType + "」的照片，请识别照片中的食物并估算克数，只输出 JSON 数组。";
    }

    private String resolveMealType(String mealType) {
        String value = text(mealType);
        if (MEAL_TYPES.contains(value)) {
            return value;
        }
        if (!value.isEmpty()) {
            throw new BusinessException("餐次必须为早餐、午餐、晚餐或加餐");
        }
        int hour = LocalTime.now().getHour();
        if (hour < 10) {
            return "早餐";
        }
        if (hour < 15) {
            return "午餐";
        }
        if (hour < 20) {
            return "晚餐";
        }
        return "加餐";
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 300 ? value : value.substring(0, 300);
    }
}
