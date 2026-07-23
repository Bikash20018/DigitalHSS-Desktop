from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os

# 2:3 poster art for the Microsoft Store listing (StoreLogos2), matching the
# look of make_boxart.py (blue->teal gradient, white circle, school icon).
W, H = 1440, 2160
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "store-assets", "poster_art.png")
ICON_SRC = os.path.join(HERE, "..", "..", "app", "src", "main", "res",
                        "mipmap-xxxhdpi", "ic_launcher.webp")


def lerp(a, b, t):
    return int(a + (b - a) * t)


# Gradient rendered small then upscaled — visually identical, much faster.
c1, c2 = (21, 101, 192), (0, 137, 123)          # #1565C0 -> #00897B
gw, gh = W // 4, H // 4
grad = Image.new("RGB", (gw, gh))
gd = ImageDraw.Draw(grad)
for y in range(gh):
    for x in range(gw):
        t = min((x / gw * 0.35) + (y / gh * 0.65), 1.0)
        gd.point((x, y), fill=(lerp(c1[0], c2[0], t),
                               lerp(c1[1], c2[1], t),
                               lerp(c1[2], c2[2], t)))
img = grad.resize((W, H), Image.LANCZOS).convert("RGBA")

# Subtle dot grid
dots = Image.new("RGBA", (W, H), (0, 0, 0, 0))
dd = ImageDraw.Draw(dots)
for y in range(0, H, 48):
    for x in range(0, W, 48):
        dd.ellipse([x - 2, y - 2, x + 2, y + 2], fill=(255, 255, 255, 25))
img = Image.alpha_composite(img, dots)

# White circle backdrop + shadow, upper third
cx, cy, r = W // 2, 780, 300
shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
sd = ImageDraw.Draw(shadow)
sd.ellipse([cx - r + 10, cy - r + 16, cx + r + 10, cy + r + 16], fill=(0, 0, 0, 60))
shadow = shadow.filter(ImageFilter.GaussianBlur(28))
img = Image.alpha_composite(img, shadow)
draw = ImageDraw.Draw(img)
draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(255, 255, 255, 255))

# School icon inside the circle
try:
    icon = Image.open(ICON_SRC).convert("RGBA")
    s = int(r * 1.35)
    icon = icon.resize((s, s), Image.LANCZOS)
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, s, s], fill=255)
    icon.putalpha(mask)
    img.paste(icon, (cx - s // 2, cy - s // 2), icon)
    draw = ImageDraw.Draw(img)
except Exception as e:
    print(f"Icon load failed: {e}")
    draw.text((cx, cy), "HSS", fill=c1, anchor="mm")


def load_font(size, bold=False):
    for p in [f"C:/Windows/Fonts/{'arialbd' if bold else 'arial'}.ttf",
              f"C:/Windows/Fonts/{'calibrib' if bold else 'calibri'}.ttf",
              "C:/Windows/Fonts/segoeui.ttf"]:
        if os.path.exists(p):
            try:
                return ImageFont.truetype(p, size)
            except OSError:
                pass
    return ImageFont.load_default()


title_y = cy + r + 130
draw.text((cx + 4, title_y + 4), "Digital HSS", font=load_font(140, bold=True),
          fill=(0, 0, 0, 80), anchor="mm")
draw.text((cx, title_y), "Digital HSS", font=load_font(140, bold=True),
          fill=(255, 255, 255, 255), anchor="mm")

sub_y = title_y + 150
draw.line([(cx - 230, sub_y - 36), (cx + 230, sub_y - 36)], fill=(255, 255, 255, 80), width=3)
draw.text((cx, sub_y), "Haraiya Secondary School", font=load_font(58),
          fill=(200, 235, 255, 220), anchor="mm")

draw.text((cx, H - 110), "Teacher Portal  •  Nepal", font=load_font(44),
          fill=(255, 255, 255, 140), anchor="mm")

img.convert("RGB").save(OUT, "PNG", dpi=(300, 300))
print(f"Saved: {os.path.abspath(OUT)}  ({W}x{H}px, 2:3)")
