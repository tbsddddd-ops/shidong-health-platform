from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "images" / "tabbar"
OUT.mkdir(parents=True, exist_ok=True)
COLORS = {"": (126, 140, 134, 255), "-active": (199, 244, 100, 255)}
SIZE = 324


def canvas():
    return Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))


def draw_overview(d, c):
    for x, h in [(70, 95), (135, 160), (200, 125)]:
        d.rounded_rectangle((x, 250 - h, x + 44, 250), radius=22, fill=c)


def draw_diet(d, c):
    d.arc((54, 108, 270, 286), 0, 180, fill=c, width=25)
    d.line((54, 196, 270, 196), fill=c, width=22)
    for x in (112, 162, 212):
        d.rounded_rectangle((x, 62, x + 18, 132), radius=9, fill=c)


def draw_fitness(d, c):
    d.rounded_rectangle((92, 132, 232, 192), radius=20, fill=c)
    for x in (46, 62, 246, 262):
        d.rounded_rectangle((x, 108 if x in (46, 262) else 124, x + 18, 216 if x in (46, 262) else 200), radius=9, fill=c)


def draw_community(d, c):
    d.ellipse((86, 56, 166, 136), fill=c)
    d.ellipse((178, 76, 242, 140), fill=c)
    d.pieslice((46, 130, 206, 286), 180, 360, fill=c)
    d.pieslice((162, 142, 296, 276), 180, 360, fill=c)


def draw_profile(d, c):
    d.ellipse((112, 52, 212, 152), fill=c)
    d.pieslice((60, 150, 264, 326), 180, 360, fill=c)


DRAW = {"overview": draw_overview, "diet": draw_diet, "fitness": draw_fitness, "community": draw_community, "profile": draw_profile}


def main():
    for name, fn in DRAW.items():
        for suffix, color in COLORS.items():
            im = canvas()
            fn(ImageDraw.Draw(im), color)
            im = im.resize((81, 81), Image.Resampling.LANCZOS)
            out = OUT / f"{name}{suffix}.png"
            im.save(out)
            print(out)


if __name__ == "__main__":
    main()
