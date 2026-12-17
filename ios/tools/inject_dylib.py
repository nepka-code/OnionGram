#!/usr/bin/env python3
"""Minimal, exact 64-bit ARM64 Mach-O LC_LOAD_DYLIB injector."""
import struct
import sys

MH_MAGIC_64 = 0xFEEDFACF
LC_LOAD_DYLIB = 0x0000000C
LC_LOAD_WEAK_DYLIB = 0x80000018


def inject(binary_path: str, dylib_path: str) -> None:
    data = bytearray(open(binary_path, "rb").read())
    magic, cputype, cpusubtype, filetype, ncmds, sizeofcmds, flags, reserved = struct.unpack_from("<IIIIIIII", data, 0)
    if magic != MH_MAGIC_64:
        raise RuntimeError(f"Unsupported Mach-O magic: 0x{magic:08x} (expected 64-bit thin ARM64)")

    if dylib_path.encode("utf-8") in data[32 : 32 + sizeofcmds]:
        print(f"[inject_dylib] Already present: {dylib_path}")
        return

    path_bytes = dylib_path.encode("utf-8") + b"\x00"
    raw_size = 24 + len(path_bytes)
    cmdsize = (raw_size + 7) & ~7  # 8-byte alignment for 64-bit Mach-O
    padded_path = path_bytes + b"\x00" * (cmdsize - raw_size)

    cmd_blob = struct.pack(
        "<IIIIII",
        LC_LOAD_DYLIB,
        cmdsize,
        24,          # name offset
        2,           # timestamp
        0x00010000,  # current_version 1.0.0
        0x00010000,  # compatibility_version 1.0.0
    ) + padded_path

    insert_pos = 32 + sizeofcmds
    # Verify padding space is free (all zeros)
    padding_slice = data[insert_pos : insert_pos + cmdsize]
    if any(b != 0 for b in padding_slice):
        raise RuntimeError(
            f"Not enough zero header padding at offset {insert_pos} for {cmdsize} bytes"
        )

    data[insert_pos : insert_pos + cmdsize] = cmd_blob
    struct.pack_into("<II", data, 16, ncmds + 1, sizeofcmds + cmdsize)

    with open(binary_path, "wb") as f:
        f.write(data)
    print(f"[inject_dylib] Injected {dylib_path} (+{cmdsize} B, ncmds={ncmds + 1}, sizeofcmds={sizeofcmds + cmdsize})")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print("Usage: inject_dylib.py <macho_binary> <@executable_path/Frameworks/...>")
        sys.exit(2)
    inject(sys.argv[1], sys.argv[2])
