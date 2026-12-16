"""生成小程序 tabBar 图标（81x81 PNG，实心单色）。

微信 tabBar 只接受 PNG/JPG，不支持 SVG，也不接受彩色渐变图标，
因此这里用基本图形绘制实心图标：未选中用系统中灰 #8E8E93，选中用系统蓝 #007AFF（与 app.json 的 tabBar 配色一致）。
运行方式：python scripts/gen-tabbar-icons.py
"""
import os

from PIL import Image, ImageDraw

SIZE = 81
SCALE = 4  # 先在 4 倍画布上绘制再缩小，得到平滑边缘
NORMAL = (0x8E, 0x8E, 0x93, 255)
ACTIVE = (0x00, 0x7A, 0xFF, 255)


def canvas():
    image = Image.new("RGBA", (SIZE * SCALE, SIZE * SCALE), (0, 0, 0, 0))
    return image, ImageDraw.Draw(image)


def box(*values):
    return [value * SCALE for value in values]


def point(x, y):
    return (round(x * SCALE), round(y * SCALE))


def dashboard(draw, color):
    """三根高低不同的柱形，表示看板统计。"""
    baseline = 68
    for left, top in ((15, 42), (34, 22), (53, 32)):
        draw.rounded_rectangle(box(left, top, left + 13, baseline), radius=5 * SCALE, fill=color)


def diet(draw, color):
    """碗与筷子，表示饮食记录。"""
    draw.pieslice(box(14, 36, 67, 89), start=0, end=180, fill=color)
    draw.line(box(29, 13, 42, 31), fill=color, width=6 * SCALE)
    draw.line(box(41, 9, 54, 27), fill=color, width=6 * SCALE)


def fitness(draw, color):
    """哑铃，表示健身管理。"""
    draw.rounded_rectangle(box(28, 36, 53, 45), radius=4 * SCALE, fill=color)
    draw.rounded_rectangle(box(18, 26, 30, 55), radius=5 * SCALE, fill=color)
    draw.rounded_rectangle(box(51, 26, 63, 55), radius=5 * SCALE, fill=color)


def ai_recipe(draw, color):
    """对话气泡加四角星，表示 AI 菜谱推荐。"""
    draw.rounded_rectangle(box(10, 14, 71, 58), radius=16 * SCALE, fill=color)
    draw.polygon([point(21, 56), point(35, 56), point(19, 73)], fill=color)
    # 四角星用透明色覆盖，形成镂空效果
    center_x, center_y, radius, waist = 40.5, 36, 13, 3.6
    draw.polygon(
        [
            point(center_x, center_y - radius),
            point(center_x + waist, center_y - waist),
            point(center_x + radius, center_y),
            point(center_x + waist, center_y + waist),
            point(center_x, center_y + radius),
            point(center_x - waist, center_y + waist),
            point(center_x - radius, center_y),
            point(center_x - waist, center_y - waist),
        ],
        fill=(0, 0, 0, 0),
    )


def profile(draw, color):
    """头像与肩部，表示个人中心。"""
    draw.ellipse(box(27, 15, 54, 42), fill=color)
    draw.pieslice(box(15, 44, 66, 95), start=180, end=360, fill=color)


ICONS = {
    "dashboard": dashboard,
    "diet": diet,
    "fitness": fitness,
    "ai-recipe": ai_recipe,
    "profile": profile,
}


def render(name, painter, color):
    image, draw = canvas()
    painter(draw, color)
    return image.resize((SIZE, SIZE), Image.LANCZOS)


def main():
    target = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "images", "tabbar")
    os.makedirs(target, exist_ok=True)
    for name, painter in ICONS.items():
        render(name, painter, NORMAL).save(os.path.join(target, name + ".png"))
        render(name, painter, ACTIVE).save(os.path.join(target, name + "-active.png"))
        print("generated", name)


if __name__ == "__main__":
    main()
