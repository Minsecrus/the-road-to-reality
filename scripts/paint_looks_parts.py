"""The sheets of paint_looks_textures.py, one function per module."""
from __future__ import annotations


def fluids(k) -> None:
    # The pump's drive sheet: wheel face at (0,0)-(8,8), its rim strip at (0,8)-(8,10).
    k['sheet']('pump_drive_running', k['ring_smear'](k['smear'](k['existing']('pump_drive'), (0, 8, 8, 10)), (0, 0, 8, 8)))


def paint_all(k) -> None:
    for painter in (fluids,):
        painter(k)
