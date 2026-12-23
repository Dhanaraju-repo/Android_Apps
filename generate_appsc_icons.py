import os
from PIL import Image, ImageDraw, ImageFont, ImageFilter

def get_font(font_name, font_size):
    """Safely loads a truetype font or falls back gracefully."""
    windir = os.environ.get("WINDIR", "C:\\Windows")
    font_paths = [
        os.path.join(windir, "Fonts", font_name),
        os.path.join(windir, "Fonts", "arial.ttf"),
        font_name,
        "arial.ttf"
    ]
    for path in font_paths:
        try:
            return ImageFont.truetype(path, font_size)
        except Exception:
            continue
    try:
        return ImageFont.load_default(size=font_size)
    except TypeError:
        return ImageFont.load_default()

def create_appsc_icon(size=1024, is_round=False):
    """Generates a high-resolution 1024x1024 APPSC Group 2 app launcher icon."""
    size = int(size)
    # Base image with RGBA
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # 1. Mask for Round or Squircle shape
    mask = Image.new("L", (size, size), 0)
    mask_draw = ImageDraw.Draw(mask)
    if is_round:
        mask_draw.ellipse((0, 0, size, size), fill=255)
    else:
        # Soft rounded squircle (corner radius ~ 22% of size)
        radius = int(size * 0.22)
        mask_draw.rounded_rectangle((0, 0, size, size), radius=radius, fill=255)

    # 2. Background Gradient (Soft sky to rich purple)
    bg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bg_draw = ImageDraw.Draw(bg)

    for y in range(size):
        factor = y / float(size)
        if factor < 0.35:
            # Sky: Lavender #E9D5FF -> Light Purple #C084FC
            sub_t = factor / 0.35
            r = int(233 + (192 - 233) * sub_t)
            g = int(213 + (132 - 213) * sub_t)
            b = int(255 + (252 - 255) * sub_t)
        elif factor < 0.70:
            # Mid: Light Purple #C084FC -> Purple #8B5CF6
            sub_t = (factor - 0.35) / 0.35
            r = int(192 + (139 - 192) * sub_t)
            g = int(132 + (92 - 132) * sub_t)
            b = int(252 + (246 - 252) * sub_t)
        else:
            # Bottom: Purple #8B5CF6 -> Dark Violet #5B21B6
            sub_t = (factor - 0.70) / 0.30
            r = int(139 + (91 - 139) * sub_t)
            g = int(92 + (33 - 92) * sub_t)
            b = int(246 + (182 - 246) * sub_t)
        bg_draw.line([(0, y), (size, y)], fill=(r, g, b, 255))

    # Soft background cloud/light arcs
    arc_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    arc_draw = ImageDraw.Draw(arc_layer)
    arc_draw.ellipse((int(-size * 0.2), int(-size * 0.3), int(size * 1.2), int(size * 0.5)), fill=(255, 255, 255, 45))
    arc_draw.ellipse((int(-size * 0.1), int(-size * 0.2), int(size * 1.1), int(size * 0.4)), fill=(255, 255, 255, 30))
    bg.alpha_composite(arc_layer)

    # 3. Capitol / Secretariat Government Building (Upper Center)
    building = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    b_draw = ImageDraw.Draw(building)

    # Building Shading / Backdrop Glow
    b_glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    g_draw = ImageDraw.Draw(b_glow)
    g_draw.ellipse((int(size * 0.2), int(size * 0.12), int(size * 0.8), int(size * 0.55)), fill=(255, 255, 255, 60))
    b_glow = b_glow.filter(ImageFilter.GaussianBlur(size * 0.05))
    building.alpha_composite(b_glow)

    # Spire Finial Top
    spire_x = int(size * 0.5)
    b_draw.ellipse((spire_x - int(size * 0.012), int(size * 0.12), spire_x + int(size * 0.012), int(size * 0.144)), fill=(76, 29, 149, 255))
    b_draw.polygon([(spire_x, int(size * 0.10)), (spire_x - int(size * 0.008), int(size * 0.13)), (spire_x + int(size * 0.008), int(size * 0.13))], fill=(91, 33, 182, 255))

    # Central Dome Base
    b_draw.rectangle([int(size * 0.44), int(size * 0.15), int(size * 0.56), int(size * 0.19)], fill=(237, 233, 254, 255))
    b_draw.ellipse([int(size * 0.43), int(size * 0.14), int(size * 0.57), int(size * 0.20)], fill=(245, 243, 255, 255))

    # Main Pediment (Triangular Gable Roof)
    pediment = [(int(size * 0.50), int(size * 0.19)), (int(size * 0.28), int(size * 0.29)), (int(size * 0.72), int(size * 0.29))]
    b_draw.polygon(pediment, fill=(255, 255, 255, 255))
    # Pediment Inner Border Shading
    b_draw.polygon([(int(size * 0.50), int(size * 0.205)), (int(size * 0.30), int(size * 0.285)), (int(size * 0.70), int(size * 0.285))], fill=(237, 233, 254, 255))

    # Pediment Cornice (Beam under triangle)
    b_draw.rectangle([int(size * 0.26), int(size * 0.29), int(size * 0.74), int(size * 0.315)], fill=(255, 255, 255, 255))
    b_draw.rectangle([int(size * 0.26), int(size * 0.31), int(size * 0.74), int(size * 0.315)], fill=(221, 214, 254, 255))

    # Columns / Pillars (Main central & side hall)
    b_draw.polygon([(int(size * 0.26), int(size * 0.315)), (int(size * 0.15), int(size * 0.35)), (int(size * 0.26), int(size * 0.35))], fill=(245, 243, 255, 255))
    b_draw.polygon([(int(size * 0.74), int(size * 0.315)), (int(size * 0.85), int(size * 0.35)), (int(size * 0.74), int(size * 0.35))], fill=(245, 243, 255, 255))
    b_draw.rectangle([int(size * 0.14), int(size * 0.35), int(size * 0.86), int(size * 0.37)], fill=(255, 255, 255, 255))

    # Pillars
    pillar_xs = [0.18, 0.24, 0.31, 0.38, 0.45, 0.52, 0.59, 0.66, 0.73, 0.79]
    pw = size * 0.032
    p_top = int(size * 0.37)
    p_bot = int(size * 0.52)
    for px_f in pillar_xs:
        px = int(size * px_f)
        b_draw.rectangle([int(px - pw * 0.6), p_top, int(px + pw * 0.6), p_bot], fill=(199, 210, 254, 255))
        b_draw.rectangle([int(px - pw * 0.4), p_top, int(px + pw * 0.4), p_bot], fill=(255, 255, 255, 255))

    # Building Base Platform (Stepped Foundation)
    b_draw.rectangle([int(size * 0.12), p_bot, int(size * 0.88), int(p_bot + size * 0.025)], fill=(255, 255, 255, 255))
    b_draw.rectangle([int(size * 0.10), int(p_bot + size * 0.025), int(size * 0.90), int(p_bot + size * 0.055)], fill=(237, 233, 254, 255))

    bg.alpha_composite(building)

    # 4. Open Book (Bottom-Left / Center-Left)
    book_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bk_draw = ImageDraw.Draw(book_layer)

    # Book Glow
    bk_glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    g_bk = ImageDraw.Draw(bk_glow)
    g_bk.ellipse((int(size * 0.08), int(size * 0.40), int(size * 0.58), int(size * 0.75)), fill=(255, 251, 235, 120))
    bk_glow = bk_glow.filter(ImageFilter.GaussianBlur(size * 0.04))
    book_layer.alpha_composite(bk_glow)

    # Book Cover / Backing (Deep indigo/purple)
    cover_pts_left = [(int(size * 0.31), int(size * 0.60)), (int(size * 0.08), int(size * 0.54)), (int(size * 0.07), int(size * 0.63)), (int(size * 0.30), int(size * 0.68))]
    cover_pts_right = [(int(size * 0.31), int(size * 0.60)), (int(size * 0.54), int(size * 0.54)), (int(size * 0.55), int(size * 0.63)), (int(size * 0.32), int(size * 0.68))]
    bk_draw.polygon(cover_pts_left, fill=(30, 27, 75, 255))
    bk_draw.polygon(cover_pts_right, fill=(30, 27, 75, 255))

    # Left Page Stack (Warm Yellow / Gold Gradient)
    page_left_outer = [
        (int(size * 0.31), int(size * 0.58)),
        (int(size * 0.09), int(size * 0.50)),
        (int(size * 0.08), int(size * 0.59)),
        (int(size * 0.30), int(size * 0.66))
    ]
    bk_draw.polygon(page_left_outer, fill=(217, 119, 6, 255))

    page_left_inner = [
        (int(size * 0.305), int(size * 0.575)),
        (int(size * 0.10), int(size * 0.505)),
        (int(size * 0.11), int(size * 0.58)),
        (int(size * 0.30), int(size * 0.645))
    ]
    bk_draw.polygon(page_left_inner, fill=(253, 224, 71, 255))

    page_left_top = [
        (int(size * 0.305), int(size * 0.575)),
        (int(size * 0.10), int(size * 0.505)),
        (int(size * 0.18), int(size * 0.48)),
        (int(size * 0.305), int(size * 0.54))
    ]
    bk_draw.polygon(page_left_top, fill=(254, 240, 138, 255))
    bk_draw.line([(int(size * 0.305), int(size * 0.575)), (int(size * 0.10), int(size * 0.505))], fill=(255, 255, 255, 255), width=max(1, int(size * 0.006)))

    # Right Page Stack
    page_right_outer = [
        (int(size * 0.315), int(size * 0.58)),
        (int(size * 0.53), int(size * 0.50)),
        (int(size * 0.54), int(size * 0.59)),
        (int(size * 0.32), int(size * 0.66))
    ]
    bk_draw.polygon(page_right_outer, fill=(217, 119, 6, 255))

    page_right_inner = [
        (int(size * 0.315), int(size * 0.575)),
        (int(size * 0.52), int(size * 0.505)),
        (int(size * 0.51), int(size * 0.58)),
        (int(size * 0.32), int(size * 0.645))
    ]
    bk_draw.polygon(page_right_inner, fill=(253, 224, 71, 255))

    page_right_top = [
        (int(size * 0.315), int(size * 0.575)),
        (int(size * 0.52), int(size * 0.505)),
        (int(size * 0.44), int(size * 0.48)),
        (int(size * 0.315), int(size * 0.54))
    ]
    bk_draw.polygon(page_right_top, fill=(254, 240, 138, 255))
    bk_draw.line([(int(size * 0.315), int(size * 0.575)), (int(size * 0.52), int(size * 0.505))], fill=(255, 255, 255, 255), width=max(1, int(size * 0.006)))

    # Spine Center Line
    bk_draw.line([(int(size * 0.31), int(size * 0.53)), (int(size * 0.31), int(size * 0.66))], fill=(30, 27, 75, 255), width=max(1, int(size * 0.012)))

    bg.alpha_composite(book_layer)

    # 5. Growth Bar Chart & Upward Arrow (Center-Right)
    chart_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c_draw = ImageDraw.Draw(chart_layer)

    # Bar 1 (Short - Left)
    b1_x = int(size * 0.62)
    b1_w = int(size * 0.08)
    b1_h = int(size * 0.10)
    b1_y = int(size * 0.60) - b1_h
    c_draw.rectangle([b1_x, b1_y, b1_x + b1_w, int(size * 0.60)], fill=(74, 222, 128, 255))
    c_draw.rectangle([b1_x, b1_y, int(b1_x + b1_w * 0.3), int(size * 0.60)], fill=(134, 239, 172, 255))

    # Bar 2 (Medium - Center)
    b2_x = int(size * 0.72)
    b2_w = int(size * 0.08)
    b2_h = int(size * 0.16)
    b2_y = int(size * 0.60) - b2_h
    c_draw.rectangle([b2_x, b2_y, b2_x + b2_w, int(size * 0.60)], fill=(34, 197, 94, 255))
    c_draw.rectangle([b2_x, b2_y, int(b2_x + b2_w * 0.3), int(size * 0.60)], fill=(74, 222, 128, 255))

    # Bar 3 (Tall - Right)
    b3_x = int(size * 0.82)
    b3_w = int(size * 0.08)
    b3_h = int(size * 0.23)
    b3_y = int(size * 0.60) - b3_h
    c_draw.rectangle([b3_x, b3_y, b3_x + b3_w, int(size * 0.60)], fill=(22, 163, 74, 255))
    c_draw.rectangle([b3_x, b3_y, int(b3_x + b3_w * 0.3), int(size * 0.60)], fill=(34, 197, 94, 255))

    # Green Upward Diagonal Arrow
    stem_pts = [
        (int(size * 0.58), int(size * 0.53)),
        (int(size * 0.84), int(size * 0.37)),
        (int(size * 0.86), int(size * 0.40)),
        (int(size * 0.60), int(size * 0.56))
    ]
    c_draw.polygon(stem_pts, fill=(34, 197, 94, 255))

    arrow_head = [
        (int(size * 0.92), int(size * 0.33)),
        (int(size * 0.81), int(size * 0.33)),
        (int(size * 0.87), int(size * 0.43))
    ]
    c_draw.polygon(arrow_head, fill=(22, 163, 74, 255))

    bg.alpha_composite(chart_layer)

    # 6. Bottom Banner & Text ("APPSC" + "GROUP 2" Pill)
    banner_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bn_draw = ImageDraw.Draw(banner_layer)

    # Dark Violet Curved Banner Background
    banner_y = int(size * 0.62)
    banner_shape = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bs_draw = ImageDraw.Draw(banner_shape)
    bs_draw.ellipse((int(-size * 0.1), int(banner_y - size * 0.05), int(size * 1.1), int(size * 1.2)), fill=(49, 46, 129, 255))
    bs_draw.rectangle([0, int(banner_y + size * 0.15), size, size], fill=(30, 27, 75, 255))
    banner_layer.alpha_composite(banner_shape)

    font_appsc = get_font("arialbd.ttf", int(size * 0.115))
    font_group = get_font("arialbd.ttf", int(size * 0.082))

    appsc_text = "APPSC"
    appsc_bbox = bn_draw.textbbox((0, 0), appsc_text, font=font_appsc)
    appsc_w = appsc_bbox[2] - appsc_bbox[0]
    appsc_h = appsc_bbox[3] - appsc_bbox[1]
    appsc_x = int((size - appsc_w) / 2.0)
    appsc_y = int(size * 0.66)

    # APPSC Text Shadow
    bn_draw.text((int(appsc_x + size * 0.004), int(appsc_y + size * 0.006)), appsc_text, font=font_appsc, fill=(15, 23, 42, 220))
    # APPSC Text White
    bn_draw.text((appsc_x, appsc_y), appsc_text, font=font_appsc, fill=(255, 255, 255, 255))

    # "GROUP 2" Yellow Pill Button
    pill_w = int(size * 0.74)
    pill_h = int(size * 0.115)
    pill_x = int((size - pill_w) / 2.0)
    pill_y = int(size * 0.795)
    pill_r = int(pill_h / 2.0)

    # Pill Shadow
    bn_draw.rounded_rectangle([pill_x, int(pill_y + size * 0.005), pill_x + pill_w, int(pill_y + pill_h + size * 0.005)], radius=pill_r, fill=(15, 23, 42, 180))
    # Pill Main Gradient (Bright Yellow #FACC15 to #EAB308)
    bn_draw.rounded_rectangle([pill_x, pill_y, pill_x + pill_w, pill_y + pill_h], radius=pill_r, fill=(250, 204, 21, 255))
    # Pill Highlight Rim
    bn_draw.rounded_rectangle([int(pill_x + size * 0.003), int(pill_y + size * 0.003), int(pill_x + pill_w - size * 0.003), int(pill_y + pill_h * 0.5)], radius=pill_r, fill=(254, 240, 138, 120))

    # GROUP 2 Text Inside Pill
    grp_text = "GROUP 2"
    grp_bbox = bn_draw.textbbox((0, 0), grp_text, font=font_group)
    grp_w = grp_bbox[2] - grp_bbox[0]
    grp_h = grp_bbox[3] - grp_bbox[1]
    grp_x = int((size - grp_w) / 2.0)
    grp_y = int(pill_y + (pill_h - grp_h) / 2.0 - size * 0.008)

    # GROUP 2 Text (Dark Navy Blue)
    bn_draw.text((grp_x, grp_y), grp_text, font=font_group, fill=(30, 27, 75, 255))

    bg.alpha_composite(banner_layer)

    # Final Masking to output shape
    img.paste(bg, (0, 0), mask)
    return img

def export_all_mipmap_icons():
    # Targets: C:/Android_Apps/app/src/main/res and C:/Android_Apps/app/src/appsc/res
    res_dirs = [
        "C:/Android_Apps/app/src/main/res",
        "C:/Android_Apps/app/src/appsc/res"
    ]

    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }

    print("Generating 1024x1024 master images...")
    master_square = create_appsc_icon(1024, is_round=False)
    master_round = create_appsc_icon(1024, is_round=True)

    for res_dir in res_dirs:
        print(f"Exporting icons to {res_dir}...")
        for density, sz in densities.items():
            target_folder = os.path.join(res_dir, density)
            os.makedirs(target_folder, exist_ok=True)

            # Resample square launcher icon
            sq_img = master_square.resize((sz, sz), Image.Resampling.LANCZOS)
            sq_img.save(os.path.join(target_folder, "ic_launcher.png"), "PNG")

            # Resample round launcher icon
            rd_img = master_round.resize((sz, sz), Image.Resampling.LANCZOS)
            rd_img.save(os.path.join(target_folder, "ic_launcher_round.png"), "PNG")
            print(f" Saved {density} ({sz}x{sz})")

        # Play Store / High-Res Store Icon (512x512)
        store_folder = os.path.join(res_dir, "mipmap-xxxhdpi")
        os.makedirs(store_folder, exist_ok=True)
        store_img = master_square.resize((512, 512), Image.Resampling.LANCZOS)
        store_img.save(os.path.join(store_folder, "ic_launcher_playstore.png"), "PNG")

if __name__ == "__main__":
    export_all_mipmap_icons()
    print("ALL LAUNCHER ICONS GENERATED & EXPORTED SUCCESSFULLY!")
