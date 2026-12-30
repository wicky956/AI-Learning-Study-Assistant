"""Draws the colored icons of Learnstead (res/drawable/art_*.xml). Every shape stands on a darker edge, like the buttons.

Run it in the folder android/tools: python3 make_art.py
"""
from pathlib import Path

OUT = Path(__file__).parent.parent / "app/src/main/res/drawable"
RED, ORANGE, YELLOW, GREEN, TEAL, BLUE, SKY, PURPLE, PINK, WHITE, CREAM, INK, GREY = (
    "#FF5D73", "#FF8A3D", "#FFC53D", "#22B573", "#2DD4BF", "#3B6FF5", "#5CB8FF", "#8B6CF6", "#F25CA5", "#FFFFFF", "#FFF3DC", "#2B3553", "#9AA6BC")


def shade(color, by):
    parts = [int(color[i:i + 2], 16) for i in (1, 3, 5)]
    end = 0 if by < 0 else 255
    return "#" + "".join(f"{round(p + (end - p) * abs(by)):02X}" for p in parts)


def path(d, color=None, line=None, width=0.0):
    fill = f'android:fillColor="{color}" ' if color else ""
    stroke = f'android:strokeColor="{line}" android:strokeWidth="{width}" android:strokeLineCap="round" android:strokeLineJoin="round" ' if line else ""
    return f'  <path {fill}{stroke}android:pathData="{d}"/>'


def rect(x, y, w, h, r):
    return f"M{x + r},{y}h{w - 2 * r}a{r},{r} 0 0 1 {r},{r}v{h - 2 * r}a{r},{r} 0 0 1 {-r},{r}h{2 * r - w}a{r},{r} 0 0 1 {-r},{-r}v{2 * r - h}a{r},{r} 0 0 1 {r},{-r}z"


def circle(x, y, r):
    return f"M{x - r},{y}a{r},{r} 0 1 0 {2 * r},0a{r},{r} 0 1 0 {-2 * r},0z"


def moved(d, dy):
    """The same shape lower. It only works for paths that go on with relative commands."""
    x, rest = d[1:].split(",", 1)
    n = 0
    while n < len(rest) and (rest[n].isdigit() or rest[n] in ".-"):
        n += 1
    return f"M{x},{float(rest[:n]) + dy}{rest[n:]}"


def solid(d, color, edge=2.5):
    return [path(moved(d, edge), shade(color, -0.28)), path(d, color)]


def shine(x, y, w):
    return [path(f"M{x},{y}h{w}", line=shade(WHITE, 0) + "", width=2.2).replace('android:strokeWidth', 'android:strokeAlpha="0.55" android:strokeWidth')]


def lines(x, y, widths, color, gap=5.5, width=2.6):
    return [path(f"M{x},{y + i * gap}h{w}", line=color, width=width) for i, w in enumerate(widths)]


ART = {
    "solve": solid(rect(8, 6, 32, 34, 6), PURPLE) + [path(rect(13, 11, 22, 8, 2.5), "#E6F6D8"), path("M27,13.5h4.5M27,16.5h4.5", line=GREEN, width=2)] + [path(rect(x, y, 5.6, 5.6, 1.8), YELLOW if (x, y) == (29.2, 31) else WHITE) for x in (13.2, 21.2, 29.2) for y in (23, 31)],
    "written": solid(rect(7, 6, 27, 34, 5), WHITE) + lines(12, 14, [16, 13, 16, 8], SKY, gap=6) + solid("M37.5,13l5,4l-14.500,18l-6.500,3l1.500,-7z", ORANGE, 1.5) + [path("M23.500,31l5,4l-6.500,3z", CREAM), path("M37.5,13l5,4l-2.500,3.100l-5,-4z", PINK)],
    "grade": solid(rect(7, 6, 28, 34, 5), WHITE) + [path("M12.500,15l2.500,2.500l4.500,-5M12.500,25l2.500,2.500l4.500,-5", line=GREEN, width=2.8), path("M24,15h6M24,25h6M13,34h9", line=GREY, width=2.6)] + solid(circle(34, 32, 9), RED, 2) + [path("M30,32.500l3,3l5.500,-6", line=WHITE, width=3)],
    "podcast": [path("M8,27v-4q0,-15 16,-15q16,0 16,15v4", line=INK, width=3.8)] + solid(rect(5, 24, 10, 15, 4.5), PINK) + solid(rect(33, 24, 10, 15, 4.5), PINK) + [path("M20,28v6M24,25v12M28,28v6", line=ORANGE, width=3)],
    "lecture": [path("M12,22q0,13 12,13q12,0 12,-13M24,35v6M17,41.500h14", line=INK, width=3.4)] + solid(rect(16.5, 5, 15, 25, 7.5), RED) + [path("M20.500,12h7M20.500,17h7M20.500,22h7", line=WHITE, width=2.4)],
    "blank": solid(rect(5, 9, 38, 28, 6), BLUE) + [path("M11,17h8M11,30h26M35,17h2", line=WHITE, width=3), path(rect(22, 13, 10.5, 8.5, 2.5), YELLOW), path("M11,23.5h16", line=WHITE, width=3)],
    "match": solid(rect(5, 7, 18, 15, 4), SKY) + solid(rect(25, 24, 18, 15, 4), GREEN) + solid(rect(25, 7, 18, 15, 4), PINK) + solid(rect(5, 24, 18, 15, 4), PINK) + [path("M27,20l-6,6", line=INK, width=3.2)],
    "timer": [path("M24,4v6M19,4.5h10M37,11l3,3", line=INK, width=3.4)] + solid(circle(24, 26, 15), RED) + [path(circle(24, 26, 10.5), WHITE), path("M24,26v-10.500a10.500,10.500 0 0 1 9.100,15.750z", YELLOW), path(circle(24, 26, 2), INK)],
    "folder": [path("M6,14a4,4 0 0 1 4,-4h8l4,5h16a4,4 0 0 1 4,4v4h-36z", shade(YELLOW, -0.2))] + solid(rect(6, 18, 36, 21, 4), YELLOW) + shine(12, 24, 12),
    "cards": solid(rect(8, 9, 22, 27, 5), YELLOW) + solid(rect(18, 13, 22, 27, 5), ORANGE) + shine(23, 18, 11) + [path(circle(29, 28, 4), WHITE)],
    "quiz": solid("M12,8h24a6,6 0 0 1 6,6v16a6,6 0 0 1 -6,6h-10l-9,6v-6h-5a6,6 0 0 1 -6,-6v-16a6,6 0 0 1 6,-6z", RED) + [path("M19.5,18.5a4.7,4.7 0 1 1 6.6,4.3q-2.1,0.9 -2.1,3.2", line=WHITE, width=3.4), path(circle(24, 30.6, 2.1), WHITE)],
    "notes": solid(rect(9, 7, 30, 33, 5), BLUE) + [path(rect(15, 12, 19, 23, 2.5), WHITE)] + lines(18.5, 18, [12, 12, 7], SKY) + [path(f"M9,{y}h4", line=INK, width=2.6) for y in (15, 23, 31)],
    "tutor": solid(rect(5, 8, 38, 25, 5), TEAL) + [path("M15,36l-3,6M33,36l3,6", line=shade(ORANGE, -0.3), width=3.4), path("M12,24l6,-7l6,5l6,-8l6,6", line=WHITE, width=3.2)],
    "exam": [path("M13,13h-6q0,11 9,12M35,13h6q0,11 -9,12", line=shade(YELLOW, -0.25), width=3.2)] + solid("M12,7h24v13a12,12 0 0 1 -24,0z", YELLOW) + solid(rect(20.5, 31, 7, 5, 1), ORANGE, 0) + solid(rect(14, 36, 20, 5, 2), PURPLE, 2) + [path("M24,11.5l2.1,4.3l4.7,0.7l-3.4,3.3l0.8,4.7l-4.2,-2.2l-4.2,2.2l0.8,-4.7l-3.4,-3.3l4.7,-0.7z", WHITE)],
    "lesson": solid("M5,12q10,-4 19,2v25q-9,-6 -19,-2z".replace("q", "q"), CREAM) + solid("M43,12q-10,-4 -19,2v25q9,-6 19,-2z", WHITE) + [path("M10,18.5q5,-1.4 9,0.6M10,24.5q5,-1.4 9,0.6M10,30.5q5,-1.4 9,0.6", line=ORANGE, width=2.4), path("M38,18.5q-5,-1.4 -9,0.6M38,24.5q-5,-1.4 -9,0.6", line=GREY, width=2.4), path("M33,9v11l2.5,-2.2l2.5,2.2v-10.6z", RED)],
    "target": solid(circle(22, 25, 16), RED) + [path(circle(22, 25, 11), WHITE), path(circle(22, 25, 6), RED), path("M22,25l15,-15", line=INK, width=3), path("M34,13v-7l7,-1l-1,6l-5.5,2z", YELLOW)],
    "pdf": solid("M13,6h15l10,10v21a4,4 0 0 1 -4,4h-21a4,4 0 0 1 -4,-4v-27a4,4 0 0 1 4,-4z", RED) + [path("M28,6v7a3,3 0 0 0 3,3h7z", shade(RED, 0.5))] + lines(15.5, 23, [17, 17, 10], WHITE),
    "camera": solid("M10,14h6l3,-5h10l3,5h6a5,5 0 0 1 5,5v15a5,5 0 0 1 -5,5h-28a5,5 0 0 1 -5,-5v-15a5,5 0 0 1 5,-5z", PURPLE) + [path(circle(24, 26, 8.5), WHITE), path(circle(24, 26, 5.5), INK), path(circle(26, 24, 1.7), WHITE), path(circle(37.5, 19.5, 1.8), YELLOW)],
    "photo": solid(rect(6, 9, 36, 29, 5), WHITE) + [path("M10,33v-17a3,3 0 0 1 3,-3h22a3,3 0 0 1 3,3v17z", SKY), path(circle(31, 19, 3.2), YELLOW), path("M10,34l9,-11l7,8l4,-4l8,7z", GREEN)],
    "text": solid("M31,7l9,9l-21,21l-11,3l2,-12z".replace("l-21", "l-21"), YELLOW, 2) + [path("M31,7l9,9l-4,4l-9,-9z", PINK), path("M8,40l1.2,-6l5,5z", INK), path("M27,41h13", line=GREY, width=3)],
    "spark": solid("M21,7q2.5,14 16,17q-13.5,3 -16,17q-2.5,-14 -16,-17q13.5,-3 16,-17z", YELLOW, 1.6) + [path("M37,5q1,5.5 6,6.5q-5,1 -6,6.5q-1,-5.5 -6,-6.5q5,-1 6,-6.5z", PURPLE), path("M38,32q0.8,4 4.5,5q-3.7,1 -4.5,5q-0.8,-4 -4.5,-5q3.7,-1 4.5,-5z", TEAL)],
    "flame": solid("M25,4q2,9 9,14q6,5 6,12q0,12 -16,12q-16,0 -16,-13q0,-7 6,-12q0,5 4,7q-1,-12 7,-20z", ORANGE, 1.5) + [path("M24,24q1,4 5,7q2,2 2,4q0,5 -7,5q-7,0 -7,-6q0,-5 7,-10z", YELLOW)],
    "calendar": solid(rect(7, 10, 34, 30, 5), WHITE) + [path("M12,10h24a5,5 0 0 1 5,5v5h-34v-5a5,5 0 0 1 5,-5z", RED), path("M16,6v7M32,6v7", line=INK, width=3.2), path("M17,29l5,5l9,-9", line=GREEN, width=3.8)],
    "clock": solid(circle(24, 24, 18), SKY) + [path(circle(24, 24, 13), WHITE), path("M24,16v8.5l6,3.5", line=INK, width=3.2)],
    "rocket": [path("M18,33q-7,1 -9,8q7,-1 11,-6z", ORANGE)] + solid("M41,7q-16,0 -25,18l8,8q18,-9 17,-26z", WHITE, 1) + [path("M17,23q-6,0 -9,6l7,1zM26,32q0,6 -6,9l-1,-7z", RED), path(circle(30.5, 17.5, 4), BLUE)],
    "medal": [path("M14,5l8,15M34,5l-8,15", line=BLUE, width=6)] + solid(circle(24, 28, 13), YELLOW) + [path("M24,20.5l2.4,4.8l5.3,0.8l-3.8,3.7l0.9,5.3l-4.8,-2.5l-4.8,2.5l0.9,-5.3l-3.8,-3.7l5.3,-0.8z", WHITE)],
    "cap": [path("M12,22v11q12,8 24,0v-11z", shade(BLUE, -0.28))] + solid("M24,8l21,10l-21,10l-21,-10z", BLUE, 2) + [path("M40,20v12", line=YELLOW, width=2.8), path(circle(40, 34, 3), YELLOW)],
    "backpack": [path("M18,11q0,-6 6,-6q6,0 6,6", line=shade(RED, -0.28), width=3.4)] + solid("M24,9q14,0 14,15v12a4,4 0 0 1 -4,4h-20a4,4 0 0 1 -4,-4v-12q0,-15 14,-15z", RED, 2) + [path(rect(15, 26, 18, 10, 3), shade(RED, 0.45)), path("M20,30.5h8", line=RED, width=2.6), path("M18,18h12", line=WHITE, width=3)],
    "college": solid(rect(8, 20, 32, 20, 2), CREAM, 2) + solid("M24,6l19,14h-38z", ORANGE, 2) + [path(f"M{x},26v9", line=shade(ORANGE, -0.2), width=4) for x in (14.5, 24, 33.5)],
    "seed": [path("M24,40v-16", line=shade(GREEN, -0.3), width=3.6)] + solid("M24,26q-1,-13 -17,-13q1,14 17,13z", GREEN, 1.5) + solid("M24,21q0,-13 17,-14q0,15 -17,14z", shade(GREEN, 0.25), 1.5) + [path("M12,41h24", line=shade(ORANGE, -0.35), width=4.5)],
    "bars": solid(rect(7, 25, 9, 14, 2.5), SKY) + solid(rect(19.5, 17, 9, 22, 2.5), YELLOW) + solid(rect(32, 8, 9, 31, 2.5), GREEN),
    "done": solid(circle(24, 23, 17), GREEN) + [path("M16,23.5l6,6l11,-12", line=WHITE, width=4.4)],
    "library": solid(rect(7, 8, 9, 32, 2), RED) + solid(rect(17.5, 12, 9, 28, 2), YELLOW) + solid("M29,11l8,-2l6,29l-8,2z", BLUE) + [path("M9.5,14h4M20,18h4M20,33h4", line=WHITE, width=2.4)],
    "crown": solid("M6,14l9,8l9,-14l9,14l9,-8l-4,24h-28z", YELLOW) + [path("M12,33h24", line=WHITE, width=2.8), path(circle(24, 26, 3), RED)],
    "bell": solid("M24,6q12,0 12,14q0,9 5,13h-34q5,-4 5,-13q0,-14 12,-14z", YELLOW) + [path("M19,38q5,7 10,0z", ORANGE), path("M17,17q1,-5 6,-6", line=WHITE, width=2.6)],
    "person": solid(circle(24, 16, 9), ORANGE, 1) + solid("M7,40q0,-14 17,-14q17,0 17,14z", BLUE, 1.5),
    "leaf": solid("M9,37q-5,-28 31,-29q2,33 -31,29z", GREEN, 2) + [path("M8,41q8,-16 22,-23M17,27v-8M22,22h9", line=shade(GREEN, 0.6), width=2.4)],
    "flask": solid("M19,7h10v12l11,18q1,4 -3,4h-26q-4,0 -3,-4l11,-18z", WHITE, 1.5) + [path("M15,28h18l5.5,9q0.6,2 -1.5,2h-26q-2.1,0 -1.5,-2z", PURPLE), path("M17,7h14", line=GREY, width=3.2), path(circle(21, 33, 2), WHITE), path(circle(28, 35, 1.4), WHITE)],
    "atom": [path("M24,17q20,0 20,7q0,7 -20,7q-20,0 -20,-7q0,-7 20,-7z", line=SKY, width=2.8), path("M30,20.5q10,17.3 4,20.8q-6,3.5 -16,-13.8q-10,-17.3 -4,-20.8q6,-3.5 16,13.8z", line=PURPLE, width=2.8), path("M18,20.5q-10,17.3 -4,20.8q6,3.5 16,-13.8q10,-17.3 4,-20.8q-6,-3.5 -16,13.8z", line=TEAL, width=2.8)] + solid(circle(24, 24, 4.6), RED, 1),
    "maths": solid(rect(6, 6, 36, 34, 7), BLUE) + [path("M12,16h8M16,12v8M28,16h8M12.8,27.2l6.4,6.4M19.2,27.2l-6.4,6.4M28,30.4h8", line=WHITE, width=3), path(circle(32, 26.4, 1.6), WHITE), path(circle(32, 34.4, 1.6), WHITE)],
    "history": solid(rect(7, 36, 34, 5, 1.5), ORANGE, 1.5) + solid(rect(9, 8, 30, 6, 2), ORANGE, 0) + [path(f"M{x},17v16", line=CREAM, width=5) for x in (15, 24, 33)] + [path(f"M{x + 1.6},17v16", line=shade(CREAM, -0.18), width=1.6) for x in (15, 24, 33)],
    "globe": solid(circle(24, 23, 17), SKY) + [path("M14,12q8,-3 9,3q0,5 -6,5q-1,6 -7,3q-1,-6 4,-11zM27,24q9,-3 11,3q-2,8 -9,9q-5,-5 -2,-12z", GREEN)],
    "language": solid(rect(5, 8, 24, 21, 5), PINK) + solid(rect(19, 19, 24, 21, 5), TEAL) + [path("M12,24l5,-11l5,11M14,20.5h6", line=WHITE, width=2.6), path("M26,26h11M31.5,23v3M27.5,35q7,-2 8,-9M28,27q2,6 8,8", line=WHITE, width=2.4)],
    "laptop": solid(rect(9, 9, 30, 21, 3.5), INK, 0) + [path(rect(12, 12, 24, 15, 1.5), SKY), path("M20,16l-4,3.5l4,3.5M28,16l4,3.5l-4,3.5", line=WHITE, width=2.6)] + solid("M5,32h38l-2,6h-34z", GREY, 2),
    "cloud": solid("M14,38a9,9 0 0 1 -1,-18a12,12 0 0 1 23,-1a9.500,9.500 0 0 1 0,19z", SKY) + [path("M24,33v-10M19.500,26.500l4.500,-4.500l4.500,4.500", line=WHITE, width=3.400)],
    "lock": [path("M16,22v-6q0,-8 8,-8q8,0 8,8v6", line=GREY, width=4)] + solid(rect(10, 20, 28, 20, 5), YELLOW) + [path(circle(24, 28.5, 2.8), INK), path("M24,29v5", line=INK, width=2.6)],
    "money": solid(circle(18, 28, 12), YELLOW) + solid(circle(31, 17, 10), GREEN) + [path("M18,22v12M21.5,24.5q-3.5,-2 -6,0q-1.6,2.6 2.5,3.5q4.500,1 3,3.600q-2.500,2.300 -6.200,0", line=WHITE, width=2.200), path("M27,17l3,3l5,-6", line=WHITE, width=2.800)],
}

for name, shapes in ART.items():
    text = "\n".join(shapes)
    (OUT / f"art_{name}.xml").write_text(
        "<!-- Made by android/tools/make_art.py -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="48dp" android:height="48dp" android:viewportWidth="48" android:viewportHeight="48">\n'
        f"{text}\n</vector>\n")
print(len(ART), "icons")
