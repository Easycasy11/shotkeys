import sys
import xml.etree.ElementTree as ET

def center(bounds):
    # bounds="[x1,y1][x2,y2]"
    parts = bounds.replace("][", ",").strip("[]").split(",")
    if len(parts) != 4:
        return None
    x1, y1, x2, y2 = [int(p) for p in parts]
    return ((x1 + x2) // 2, (y1 + y2) // 2)

def main():
    path, needle = sys.argv[1], sys.argv[2].lower()
    tree = ET.parse(path)
    for node in tree.iter("node"):
        text = (node.get("text") or "").strip()
        desc = (node.get("content-desc") or "").strip()
        if needle in text.lower() or needle in desc.lower():
            c = center(node.get("bounds") or "")
            if c:
                print("%d %d" % c)
                return
    print("")

main()
