import os, json
from PIL import Image, ImageDraw

BASE = "src/main/resources"
TEX = os.path.join(BASE, "assets/falchioncombat/textures/item")
MOD_ITEM = os.path.join(BASE, "assets/falchioncombat/models/item")
LANG = os.path.join(BASE, "assets/falchioncombat/lang")
EF_CAP = os.path.join(BASE, "data/falchioncombat/capabilities/weapons")

for d in [TEX, MOD_ITEM, LANG, EF_CAP]:
    os.makedirs(d, exist_ok=True)

def save_icon(name, draw_fn):
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    draw_fn(d)
    img.save(os.path.join(TEX, f"{name}.png"))
    with open(os.path.join(MOD_ITEM, f"{name}.json"), "w") as f:
        json.dump({
            "parent": "minecraft:item/handheld",
            "textures": {"layer0": f"falchioncombat:item/{name}"}
        }, f, indent=2)

# Falchion Longsword
def draw_sword(d):
    d.line((5, 26, 9, 22), fill=(92, 60, 32, 255), width=3)      # grip
    d.line((4, 27, 6, 25), fill=(212, 175, 55, 255), width=4)    # pommel
    d.line((6, 19, 13, 26), fill=(180, 145, 55, 255), width=3)   # guard
    d.line((10, 21, 27, 4), fill=(205, 215, 225, 255), width=4)  # blade
    d.line((11, 20, 28, 3), fill=(245, 250, 255, 255), width=2)  # bright edge
    d.line((12, 22, 26, 8), fill=(120, 132, 145, 255), width=1)  # fuller

# Iron Halberd
def draw_halberd(d):
    d.line((3, 29, 27, 5), fill=(115, 78, 42, 255), width=3)     # pole
    d.polygon([(20, 10), (28, 3), (26, 12)], fill=(230, 238, 245, 255)) # spear tip
    d.polygon([(14, 14), (21, 6), (25, 13), (19, 20)], fill=(175, 185, 195, 255)) # axe head
    d.polygon([(17, 11), (22, 7), (24, 12)], fill=(240, 245, 255, 255)) # bright edge
    d.polygon([(22, 14), (28, 17), (23, 18)], fill=(140, 150, 160, 255)) # back spike

# Knight Claymore (huge red-accented greatsword)
def draw_claymore(d):
    d.line((4, 27, 9, 22), fill=(72, 42, 28, 255), width=4)      # grip
    d.ellipse((2, 26, 6, 30), fill=(195, 45, 45, 255))           # crimson pommel
    d.line((5, 18, 14, 27), fill=(150, 155, 165, 255), width=3)  # wide crossguard
    d.polygon([(10, 21), (27, 2), (29, 5), (12, 24)], fill=(195, 202, 212, 255)) # wide blade
    d.line((11, 21, 28, 4), fill=(255, 95, 85, 255), width=1)    # glowing rune ridge
    d.line((13, 19, 26, 3), fill=(250, 252, 255, 255), width=1)  # sharp edge

# Duel Horn (spawns Iron Knight opponent)
def draw_horn(d):
    d.arc((6, 6, 26, 26), start=40, end=250, fill=(215, 185, 115, 255), width=6)
    d.arc((8, 8, 24, 24), start=45, end=245, fill=(245, 225, 165, 255), width=2)
    d.ellipse((19, 5, 27, 13), fill=(175, 40, 40, 255), outline=(235, 195, 85, 255))

save_icon("falchion_sword", draw_sword)
save_icon("iron_halberd", draw_halberd)
save_icon("knight_claymore", draw_claymore)
save_icon("duel_horn", draw_horn)

# Mod icon
os.makedirs(os.path.join(BASE, "assets/falchioncombat"), exist_ok=True)
icon = Image.open(os.path.join(TEX, "knight_claymore.png")).resize((64, 64), Image.NEAREST)
icon.save(os.path.join(BASE, "assets/falchioncombat/icon.png"))

# Lang files
with open(os.path.join(LANG, "en_us.json"), "w") as f:
    json.dump({
        "itemGroup.falchioncombat": "Falchion Combat",
        "item.falchioncombat.falchion_sword": "Falchion Longsword",
        "item.falchioncombat.iron_halberd": "Iron Halberd",
        "item.falchioncombat.knight_claymore": "Knight's Claymore",
        "item.falchioncombat.duel_horn": "Duel Knight Horn"
    }, f, indent=2)

with open(os.path.join(LANG, "vi_vn.json"), "w", encoding="utf-8") as f:
    json.dump({
        "itemGroup.falchioncombat": "Falchion Combat",
        "item.falchioncombat.falchion_sword": "Trường Kiếm Falchion",
        "item.falchioncombat.iron_halberd": "Kích Sắt Hiệp Sĩ",
        "item.falchioncombat.knight_claymore": "Đại Kiếm Claymore",
        "item.falchioncombat.duel_horn": "Tù Và Gọi Hiệp Sĩ"
    }, f, indent=2, ensure_ascii=False)

# Optional Epic Fight weapon capabilities (auto-activated when Epic Fight is installed)
caps = {
    "falchion_sword": {"type": "epicfight:longsword", "attributes": {"two_hand": {"armor_negation": 15.0, "impact": 1.6, "max_strikes": 3}}},
    "iron_halberd": {"type": "epicfight:spear", "attributes": {"two_hand": {"armor_negation": 25.0, "impact": 2.4, "max_strikes": 4}}},
    "knight_claymore": {"type": "epicfight:greatsword", "attributes": {"two_hand": {"armor_negation": 20.0, "impact": 3.5, "max_strikes": 5}}}
}
for k, v in caps.items():
    with open(os.path.join(EF_CAP, f"{k}.json"), "w") as f:
        json.dump(v, f, indent=2)

print("Generated Falchion Combat assets successfully.")
