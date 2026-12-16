export const MEALS = ['早餐', '午餐', '晚餐', '加餐']

export const WEEKDAYS = ['星期一', '星期二', '星期三', '星期四', '星期五', '星期六', '星期日']

export const INTENSITY_TEXTS = ['很低', '较低', '适中', '较高', '很高']

export const EMOTION_OPTIONS = ['疲惫', '工作疲惫', '社交聚会', '生理期', '状态良好']

export const ACTIVITY_LEVELS = ['久坐', '轻度活动', '中度活动', '高度活动', '极高活动']

export const PREFERENCE_OPTIONS = ['中式', '西式', '清淡', '咸香', '鲜香', '酸甜', '甜']

export const ALLERGY_OPTIONS = ['虾', '牛奶', '鸡蛋', '花生', '坚果', '海鲜']

export const FITNESS_GOALS = ['增肌', '减脂', '维持']

export const GENDERS = ['男', '女', '未设置']

export const LEVEL_OPTIONS = [1, 2, 3, 4, 5]

export function intensityText(value) {
  return INTENSITY_TEXTS[Number(value || 1) - 1] || `${value} 级`
}

export const RULE_LABELS = {
  caloriesWithin20Percent: '热量偏差不超过 20%',
  proteinSufficient: '蛋白质达到目标 80% 以上',
  fatWithinRange: '脂肪供能比在合理范围',
  mealDiversity: '食材多样性达到 7 类',
  allergyFiltered: '已过滤忌口食材'
}

export const MISSING_LABELS = {
  height: '身高',
  weight: '体重',
  fitnessGoal: '健身目标'
}
