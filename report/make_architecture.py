"""Clean layered architecture diagram for the ShopStream report."""
import os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.dirname(os.path.abspath(__file__))
FONT = r"C:\Windows\Fonts\segoeui.ttf"
BOLD = r"C:\Windows\Fonts\segoeuib.ttf"
ITALIC = r"C:\Windows\Fonts\segoeuii.ttf"

NAVY = (23, 50, 77)
TEAL = (31, 122, 140)
AMBER = (184, 112, 28)
RED = (157, 63, 63)
GREY = (91, 103, 112)
LIGHT = (238, 244, 247)
PALE_RED = (251, 238, 238)
PALE_TEAL = (232, 243, 245)
WHITE = (255, 255, 255)


def f(size, bold=False, italic=False):
    return ImageFont.truetype(BOLD if bold else (ITALIC if italic else FONT), size)


def box(d, rect, title, sub="", color=NAVY, fill=LIGHT, ts=30, ss=20, radius=16):
    d.rounded_rectangle(rect, radius=radius, fill=fill, outline=color, width=3)
    x1, y1, x2, y2 = rect
    cy = (y1 + y2) / 2
    if sub:
        d.text(((x1 + x2) / 2, cy - 17), title, font=f(ts, True), fill=color, anchor="mm")
        d.text(((x1 + x2) / 2, cy + 22), sub, font=f(ss), fill=GREY, anchor="mm")
    else:
        d.text(((x1 + x2) / 2, cy), title, font=f(ts, True), fill=color, anchor="mm")


def arrow(d, p1, p2, color=GREY, width=4, dash=False, head=14):
    import math
    x1, y1 = p1
    x2, y2 = p2
    if dash:
        dist = math.hypot(x2 - x1, y2 - y1)
        ux, uy = (x2 - x1) / dist, (y2 - y1) / dist
        pos = 0
        while pos < dist - head:
            end = min(pos + 12, dist - head)
            d.line([(x1 + ux * pos, y1 + uy * pos), (x1 + ux * end, y1 + uy * end)],
                   fill=color, width=width)
            pos += 22
    else:
        d.line([p1, p2], fill=color, width=width)
    angle = math.atan2(y2 - y1, x2 - x1)
    left = (x2 - head * math.cos(angle - 0.42), y2 - head * math.sin(angle - 0.42))
    right = (x2 - head * math.cos(angle + 0.42), y2 - head * math.sin(angle + 0.42))
    d.polygon([(x2, y2), left, right], fill=color)


def main():
    W, H = 2200, 1500
    img = Image.new("RGB", (W, H), WHITE)
    d = ImageDraw.Draw(img)

    d.text((60, 42), "ShopStream - deployment view", font=f(52, True), fill=NAVY)
    d.text((62, 115), "One public port, five business services, three infrastructure services and two private databases.",
           font=f(23), fill=GREY)

    # edge
    box(d, (80, 215, 380, 325), "Client", "Postman / browser", TEAL, LIGHT, 30, 20)
    box(d, (460, 215, 920, 325), "api-gateway :8080", "Spring Cloud Gateway  +  X-Request-Id", AMBER, LIGHT, 30, 20)
    d.line([(380, 270), (460, 270)], fill=AMBER, width=4)
    d.polygon([(460, 270), (446, 262), (446, 278)], fill=AMBER)
    d.text((420, 245), "HTTPS", font=f(17), fill=AMBER, anchor="mm")

    # control plane
    d.rounded_rectangle((1490, 175, 2140, 385), radius=16, fill=PALE_TEAL, outline=TEAL, width=3)
    d.text((1515, 195), "Control plane", font=f(24, True), fill=TEAL)
    box(d, (1515, 235, 1800, 330), "discovery-server", "Eureka :8761", TEAL, WHITE, 24, 18)
    box(d, (1825, 235, 2115, 330), "config-server", "native folder :8888", TEAL, WHITE, 24, 18)


    # service tier
    y1, y2 = 470, 625
    xs = [80, 415, 750, 1085, 1420, 1755]
    services = [
        ("product-service #1", "products, stock, Redis cache", NAVY),
        ("product-service #2", "same image, 2nd instance", NAVY),
        ("order-service", "orders + state machine", NAVY),
        ("cart-service", "@RedisHash carts", NAVY),
        ("search-service", "Elasticsearch query API", NAVY),
        ("notification-service", "logs the customer e-mail", NAVY),
    ]
    for x, (title, sub, color) in zip(xs, services):
        box(d, (x, y1, x + 300, y2), title, sub, color, LIGHT, 26, 18)

    # gateway fan-out as a bus
    bus_y = 390
    d.line([(690, 325), (690, bus_y)], fill=AMBER, width=4)
    d.line([(230, bus_y), (1900, bus_y)], fill=AMBER, width=4)
    for x in xs:
        cx = x + 150
        d.line([(cx, bus_y), (cx, y1)], fill=AMBER, width=4)
        d.polygon([(cx, y1), (cx - 8, y1 - 14), (cx + 8, y1 - 14)], fill=AMBER)
    d.text((1100, 360), "lb://service-name   (Eureka registry + Spring Cloud LoadBalancer)",
           font=f(18), fill=AMBER, anchor="mm")

    # data / event tier
    d.rounded_rectangle((60, 760, 2140, 1125), radius=18, fill=(247, 249, 250), outline=GREY, width=2)
    d.text((90, 785), "Infrastructure services and private data stores  -  internal Docker network only",
           font=f(25, True), fill=GREY)
    # all services feed the infrastructure tier
    collect_y = 690
    d.line([(230, collect_y), (1905, collect_y)], fill=GREY, width=3)
    for x in xs:
        cx = x + 150
        d.line([(cx, 625), (cx, collect_y)], fill=GREY, width=3)
    arrow(d, (1100, collect_y), (1100, 760), GREY, 5)
    d.text((1120, 720), "REST / Feign  |  Kafka events  |  Redis  |  JDBC", font=f(18), fill=GREY)

    box(d, (95, 845, 760, 1050), "Apache Kafka 4.0 KRaft",
        "order-events  |  inventory-events  |  product-events", RED, PALE_RED, 28, 18, 14)
    box(d, (800, 875, 1080, 1020), "Redis 8", "carts + product cache", RED, PALE_RED, 26, 18, 14)
    box(d, (1120, 875, 1480, 1020), "Elasticsearch 9.1", "products read model", RED, PALE_RED, 26, 18, 14)
    box(d, (1520, 875, 1790, 1020), "product-db", "MySQL 8.4", RED, PALE_RED, 24, 18, 14)
    box(d, (1830, 875, 2100, 1020), "order-db", "MySQL 8.4", RED, PALE_RED, 24, 18, 14)

    d.text((60, 1180), "Data ownership: product-service owns product-db and stock; order-service owns order-db; "
                       "search-service owns only a derived index; cart-service owns only Redis keys.",
           font=f(19), fill=GREY)
    d.text((60, 1225), "The gateway is the only container with a host port. Kafka keys are orderId (order and inventory "
                       "topics) and productId (product topic).",
           font=f(19), fill=GREY)

    img = img.crop((0, 0, 2200, 1280))
    path = os.path.join(OUT, "architecture.png")
    img.save(path, "PNG")
    print("wrote", path, img.size)


if __name__ == "__main__":
    main()

