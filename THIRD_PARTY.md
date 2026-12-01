Dual Link uses mGBA 0.10.5 (commit 26b7884bc25a5933960f3cdcd98bac1ae14d42e2), licensed under the Mozilla Public License 2.0.
The matching source is in the accompanying Dual-Link source archive.
Native lockstep callbacks in native/engine.c adapt the upstream MPL-covered Qt MultiplayerController.
Upstream: https://github.com/mgba-emu/mgba/tree/0.10.5
Additional license notices are provided under mgba/res/licenses in the source archive.

This build backports GBA VRAM reset (39bb4cf) and DMA count latching (01300f9 and 9979cf8) from upstream mGBA to 0.10.5. The source archive contains the adapted code.

The interface uses the Silkscreen font under SIL Open Font License 1.1. See src/main/res/raw/silkscreen_license.txt.

Nintendo DS emulation uses melonDS 1.1 (commit b86390e4428bf38ce4c1ce0e9ca446d6d25955e8), distributed under GPL-3.0-or-later.
The accompanying source archive includes melonDS, its bundled dependencies, the Dual Link Nintendo DS bridge, and the build script.
See melonDS/LICENSE, the notices in melonDS/src, and upstream at https://github.com/melonDS-emu/melonDS/tree/1.1.
