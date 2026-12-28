import sys
from PIL import Image, ImageDraw, ImageFont
FONT = sys.argv[1]; OUT = sys.argv[2]
S = 2  # render a 2x y luego se reduce
W, H = 1600, 780
BG = (15, 17, 21); CARD = (26, 29, 36); LINE = (38, 43, 53)
TEXT = (242, 244, 247); MUTED = (154, 163, 178)
TQ = (61, 217, 193); TQ_DARK = (11, 31, 28); PULSE = (42, 107, 98); HALO = (22, 51, 47)
TRACK = (42, 47, 58); DARK = (26, 29, 36); GRAY_FILL = (42, 47, 58); GRAY_STROKE = (90, 98, 114)
GRAY_ICON = (201, 208, 220); AMBER = (255, 176, 103); ON_AMBER = (43, 26, 8)

img = Image.new("RGB", (W * S, H * S), BG)
d = ImageDraw.Draw(img)
def f(name, size): return ImageFont.truetype(f"{FONT}/{name}.ttf", size * S)
title_f = f("space_grotesk_bold", 44); sub_f = f("inter_regular", 20)
name_f = f("inter_semibold", 21); desc_f = f("inter_regular", 16); num_f = f("space_grotesk_bold", 34)

def circle(cx, cy, r, fill=None, outline=None, width=0):
    d.ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=fill, outline=outline, width=int(width * S))

def line(points, color, width):
    d.line([(x * S, y * S) for x, y in points], fill=color, width=int(width * S), joint="curve")
    for x, y in (points[0], points[-1]):
        circle(x, y, width / 2, fill=color)

def eye(cx, cy, color):
    d.ellipse([(cx - 13) * S, (cy - 8) * S, (cx + 13) * S, (cy + 8) * S], outline=color, width=int(2.4 * S))
    circle(cx, cy, 4, outline=color, width=2.4)

def hand(cx, cy, color):
    w = 2.6
    for dx, top in ((-6, -13), (-1, -15), (4, -14), (9, -11)):
        line([(cx + dx, cy - 1), (cx + dx, cy + top)], color, w)
    line([(cx - 10, cy + 2), (cx - 14, cy - 5)], color, w)
    d.arc([(cx - 10) * S, (cy - 6) * S, (cx + 11) * S, (cy + 14) * S], 0, 180, fill=color, width=int(w * S))

def arrow_down(cx, cy, color):
    line([(cx, cy - 11), (cx, cy + 11)], color, 3)
    line([(cx - 8, cy + 3), (cx, cy + 11), (cx + 8, cy + 3)], color, 3)

def pause(cx, cy, color):
    line([(cx - 5, cy - 9), (cx - 5, cy + 9)], color, 3.4)
    line([(cx + 5, cy - 9), (cx + 5, cy + 9)], color, 3.4)

def question(cx, cy, color):
    d.arc([(cx - 7) * S, (cy - 13) * S, (cx + 7) * S, (cy + 1) * S], 180, 400, fill=color, width=int(3 * S))
    line([(cx + 3, cy - 1), (cx, cy + 3), (cx, cy + 5)], color, 3)
    circle(cx, cy + 11, 2, fill=color)

R_OUT, R_CORE = 46, 40
def sphere(kind, cx, cy):
    if kind == "off":
        circle(cx, cy, R_CORE, fill=GRAY_FILL, outline=GRAY_STROKE, width=2); hand(cx, cy, GRAY_ICON)
    elif kind == "starting":
        circle(cx, cy, R_CORE, fill=DARK, outline=(45, 118, 107), width=2); eye(cx, cy, (45, 118, 107))
    elif kind == "looking":
        circle(cx, cy, R_OUT, outline=PULSE, width=3)
        circle(cx, cy, R_CORE, fill=DARK, outline=TQ, width=3); eye(cx, cy, TQ)
    elif kind == "armed":
        circle(cx, cy, R_OUT - 2, outline=TRACK, width=5)
        d.arc([(cx - R_OUT + 2) * S, (cy - R_OUT + 2) * S, (cx + R_OUT - 2) * S, (cy + R_OUT - 2) * S], -90, -90 + 252, fill=TQ, width=int(5 * S))
        circle(cx, cy, R_CORE - 2, fill=TQ)
        d.text((cx * S, cy * S), "7", font=num_f, fill=TQ_DARK, anchor="mm")
    elif kind == "gesture":
        circle(cx, cy, R_OUT - 1, fill=HALO); circle(cx, cy, R_CORE, fill=TQ); arrow_down(cx, cy, TQ_DARK)
    elif kind == "blocked":
        circle(cx, cy, R_CORE, fill=GRAY_FILL, outline=AMBER, width=2); arrow_down(cx, cy, GRAY_ICON)
    elif kind == "paused":
        circle(cx, cy, R_CORE, fill=AMBER); pause(cx, cy, ON_AMBER)
    elif kind == "unsure":
        circle(cx, cy, R_CORE, fill=DARK, outline=AMBER, width=3); question(cx, cy, AMBER)

states = [
    ("off", "Apagada", "La cámara no mira ni gasta batería."),
    ("starting", "Encendiendo", "Preparando la cámara."),
    ("looking", "Mirando", "Te ve. Abre la mano 1 s para armar."),
    ("armed", "Armada", "Lista para gestos; cuenta los segundos."),
    ("gesture", "Gesto hecho", "Muestra el icono del gesto, aquí scroll."),
    ("blocked", "Visto sin armar", "Lo vio, pero no actuó."),
    ("paused", "En pausa", "Puño 1 s para pausar o seguir."),
    ("unsure", "No está segura", "Entre puño y pulgar: no hace nada."),
]

d.text((60 * S, 50 * S), "Estados de la esfera", font=title_f, fill=TEXT)
d.text((60 * S, 108 * S), "La esfera flota sobre tus apps y dice de un vistazo qué está pasando.", font=sub_f, fill=MUTED)
cols, gap, top = 4, 24, 170
cw = (W - 120 - gap * (cols - 1)) / cols
ch = (H - top - 60 - gap) / 2
for i, (kind, name, desc) in enumerate(states):
    x = 60 + (i % cols) * (cw + gap); y = top + (i // cols) * (ch + gap)
    d.rounded_rectangle([x * S, y * S, (x + cw) * S, (y + ch) * S], radius=24 * S, fill=CARD, outline=LINE, width=S)
    sphere(kind, x + cw / 2, y + 96)
    d.text(((x + cw / 2) * S, (y + 176) * S), name, font=name_f, fill=TEXT, anchor="mm")
    d.text(((x + cw / 2) * S, (y + 208) * S), desc, font=desc_f, fill=MUTED, anchor="mm")

img.resize((W, H), Image.LANCZOS).save(OUT, optimize=True)
print("ok", OUT)
