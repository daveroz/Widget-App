"""Worldly's app icon (3.0), in Nova's app icon family (Nova_Visuals' tools/app_icon.py, copied beside this file as
tools/app_icon.py): on black, the "widgets" mark, three square tiles drawn in one light grey line and the fourth turned
45 degrees and filled in clay, with the light's small bright point above it. Until 2.62 a widget in a crystal ball.

Writes, from the repository root (needs numpy and Pillow):
  app/src/main/res/mipmap-*dpi/        the adaptive icon's layers and the legacy icons (png)
  app/src/main/res/drawable/           the themed-icon silhouette (ic_launcher_monochrome.xml)
  assets/icon.png                      the master picture, 1024 x 1024

    python3 tools/make_icon.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import app_icon as A  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def main():
    A.write_res('worldly', os.path.join(ROOT, 'app/src/main/res'))
    A.render('worldly', 1024).convert('RGB').save(os.path.join(ROOT, 'assets/icon.png'), optimize=True)


if __name__ == '__main__':
    main()
