package com.gzgs.health.diet.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.diet.entity.DietRecord;
import com.gzgs.health.diet.entity.DietRequests;
import com.gzgs.health.diet.entity.FoodDictionary;
import com.gzgs.health.diet.mapper.FoodDictionaryMapper;
import com.gzgs.health.recommendation.rag.LlmClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietVisionServiceTest {
    private static final LocalDate DATE = LocalDate.of(2026, 9, 23);
    /** 32×32 的 PNG，字节数高于最小长度阈值，用于覆盖“图片合法、继续调用模型”的分支。 */
    private static final String VALID_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAAXNSR0IArs4c6QAAAARnQU1BAACxjwv8YQUAAAAJcEhZcwAADsMAAA7DAcdvqGQAAAAySURBVFhH7c4hAQAACMAw2hGE/hnAEwDMxM3Voiv7s9jjOgAAAAAAAAAAAAAAAAAAgAFNYaCXEG+JgwAAAABJRU5ErkJggg==";

    @Mock private DietService dietService;
    @Mock private FoodDictionaryMapper foodMapper;
    @Mock private LlmClient llmClient;

    private DietVisionService service;

    @BeforeEach
    void setUp() {
        service = new DietVisionService(new LlmClient("", "", "", 1000), dietService, foodMapper);
    }

    @Test
    void shouldReportUnavailableWhenModelNotConfigured() {
        Map<String, Object> result = service.analyze(7L, request("午餐"));

        assertFalse((Boolean) result.get("available"));
        assertEquals("未配置视觉识别模型", result.get("source"));
        assertTrue(((List<?>) result.get("records")).isEmpty());
        assertTrue(String.valueOf(result.get("message")).contains("手动挑选"));
        verify(dietService, never()).add(anyLong(), any(DietRequests.RecordRequest.class));
    }

    @Test
    void shouldWriteRecordsForMatchedFoods() {
        service = new DietVisionService(visionClient("```json\n[{\"foodName\":\"米饭\",\"grams\":150},"
                + "{\"foodName\":\"鸡胸肉\",\"grams\":\"200\"}]\n```"), dietService, foodMapper);
        when(foodMapper.selectOne(any(Wrapper.class))).thenReturn(food(1L, "米饭"), food(2L, "鸡胸肉"));
        when(dietService.add(eq(7L), any(DietRequests.RecordRequest.class)))
                .thenReturn(saved(101L, "米饭"), saved(102L, "鸡胸肉"));

        Map<String, Object> result = service.analyze(7L, request("午餐"));

        assertTrue((Boolean) result.get("available"));
        assertEquals("大语言模型视觉识别", result.get("source"));
        assertEquals("vl-model", result.get("model"));
        List<?> items = (List<?>) result.get("items");
        assertEquals(2, items.size());
        assertTrue(((List<?>) result.get("unmatched")).isEmpty());
        assertEquals(2, ((List<?>) result.get("records")).size());
        assertTrue(String.valueOf(result.get("message")).contains("已写入「午餐」记录 2 条"));
        assertEquals(101L, ((Map<?, ?>) items.get(0)).get("recordId"));

        ArgumentCaptor<DietRequests.RecordRequest> captor = ArgumentCaptor.forClass(DietRequests.RecordRequest.class);
        verify(dietService, times(2)).add(eq(7L), captor.capture());
        DietRequests.RecordRequest first = captor.getAllValues().get(0);
        assertEquals(1L, first.getFoodId());
        assertEquals(0, new BigDecimal("150").compareTo(first.getQuantity()));
        assertEquals("午餐", first.getMealType());
        assertEquals(DATE, first.getRecordDate());
        assertEquals("AI 识图记录", first.getRemark());
    }

    @Test
    void shouldReportUnmatchedFoodsWithoutWriting() {
        service = new DietVisionService(visionClient("[{\"foodName\":\"秘制酱汁牛排\",\"grams\":180}]"),
                dietService, foodMapper);
        when(foodMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        Map<String, Object> result = service.analyze(7L, request("晚餐"));

        assertTrue((Boolean) result.get("available"));
        assertEquals(1, ((List<?>) result.get("unmatched")).size());
        assertTrue(((List<?>) result.get("records")).isEmpty());
        assertTrue(String.valueOf(result.get("message")).contains("未写入记录"));
        verify(dietService, never()).add(anyLong(), any(DietRequests.RecordRequest.class));
    }

    @Test
    void shouldReturnEmptyItemsWhenReplyIsNotJson() {
        service = new DietVisionService(visionClient("抱歉，这张照片太暗，我看不清。"), dietService, foodMapper);

        Map<String, Object> result = service.analyze(7L, request("加餐"));

        assertTrue((Boolean) result.get("available"));
        assertTrue(((List<?>) result.get("items")).isEmpty());
        assertTrue(String.valueOf(result.get("message")).contains("没有识别到明确的食物"));
        verify(dietService, never()).add(anyLong(), any(DietRequests.RecordRequest.class));
    }

    @Test
    void shouldRejectEmptyImageAndInvalidMealType() {
        DietRequests.VisionRequest noImage = new DietRequests.VisionRequest();
        noImage.setMealType("午餐");
        assertThrows(BusinessException.class, () -> service.analyze(7L, noImage));

        DietRequests.VisionRequest badMeal = request("夜宵");
        assertThrows(BusinessException.class, () -> service.analyze(7L, badMeal));
    }

    @Test
    void shouldRejectImageThatIsNotDecodable() {
        service = new DietVisionService(llmClient, dietService, foodMapper);
        DietRequests.VisionRequest request = request("午餐");
        request.setImage("这不是-base64-!!!");

        Map<String, Object> result = service.analyze(7L, request);

        assertFalse((Boolean) result.get("available"));
        assertEquals("照片无法识别", result.get("source"));
        assertTrue(String.valueOf(result.get("message")).contains("不是有效的图片"));
        verify(llmClient, never()).vision(any(), any(), any(), any());
        verify(dietService, never()).add(anyLong(), any(DietRequests.RecordRequest.class));
    }

    @Test
    void shouldRejectImageWithUnsupportedFormat() {
        service = new DietVisionService(llmClient, dietService, foodMapper);
        DietRequests.VisionRequest request = request("午餐");
        request.setImage(Base64.getEncoder().encodeToString(new byte[600]));

        Map<String, Object> result = service.analyze(7L, request);

        assertFalse((Boolean) result.get("available"));
        assertTrue(String.valueOf(result.get("message")).contains("仅支持 jpeg、png、gif、webp"));
        verify(llmClient, never()).vision(any(), any(), any(), any());
    }

    @Test
    void shouldRejectTruncatedImage() {
        service = new DietVisionService(llmClient, dietService, foodMapper);
        DietRequests.VisionRequest request = request("午餐");
        // 只有 PNG 头，长度低于最小字节数阈值，等价于拍摄失败后留下的残片
        request.setImage(Base64.getEncoder().encodeToString(
                new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 }));

        Map<String, Object> result = service.analyze(7L, request);

        assertFalse((Boolean) result.get("available"));
        assertTrue(String.valueOf(result.get("message")).contains("照片内容过小"));
        verify(llmClient, never()).vision(any(), any(), any(), any());
    }

    private DietRequests.VisionRequest request(String mealType) {
        DietRequests.VisionRequest request = new DietRequests.VisionRequest();
        request.setImage(VALID_PNG);
        request.setMediaType("image/jpeg");
        request.setMealType(mealType);
        request.setRecordDate(DATE);
        return request;
    }

    /** 已配置地址与密钥、并固定返回指定文本的视觉客户端。 */
    private LlmClient visionClient(String reply) {
        return new LlmClient("https://example.com/v1", "key", "vl-model", 1000) {
            @Override
            public String vision(String systemPrompt, String userPrompt, String imageBase64, String mediaType) {
                return reply;
            }
        };
    }

    private FoodDictionary food(Long id, String name) {
        FoodDictionary food = new FoodDictionary();
        food.setId(id);
        food.setName(name);
        food.setCalories(BigDecimal.valueOf(116));
        food.setProtein(BigDecimal.valueOf(2.6));
        food.setFat(BigDecimal.valueOf(0.9));
        food.setCarbs(BigDecimal.valueOf(25.6));
        food.setUnit("克");
        food.setStatus(1);
        food.setIsTemplate(0);
        return food;
    }

    private DietRecord saved(Long id, String name) {
        DietRecord record = new DietRecord();
        record.setId(id);
        record.setFoodName(name);
        record.setCalories(BigDecimal.valueOf(174));
        record.setProtein(BigDecimal.valueOf(3.9));
        record.setFat(BigDecimal.valueOf(1.35));
        record.setCarbs(BigDecimal.valueOf(38.4));
        return record;
    }
}
