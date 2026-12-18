# measure each numeral's radial extent (watch px) from the rendered layer
from PIL import Image
import math, sys
im = Image.open(sys.argv[1]).split()[-1]; W = im.size[0]; s = 480 / W
px = im.load()
for h in range(1, 13):
    a = math.radians(-h * 30); cx, cy = W/2 + 226/s*math.sin(a), W/2 - 226/s*math.cos(a)
    rs = []
    for y in range(int(cy-45), int(cy+45)):
        for x in range(int(cx-45), int(cx+45)):
            if 0 <= x < W and 0 <= y < W and px[x, y] > 128:
                rs.append(math.hypot(x - W/2, y - W/2) * s)
    print(h, round(min(rs),1), round(max(rs),1), 'mid', round((min(rs)+max(rs))/2,1))
