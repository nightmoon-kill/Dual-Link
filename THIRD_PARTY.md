Dual Link uses mGBA 0.10.5 (commit 26b7884bc25a5933960f3cdcd98bac1ae14d42e2), licensed under the Mozilla Public License 2.0.
Run prepare-mgba.sh to check out the pinned upstream source and apply the included patch. The release source archive also includes the patched mGBA tree.
Native lockstep callbacks in native/engine.c adapt the upstream MPL-covered Qt MultiplayerController.
Upstream: https://github.com/mgba-emu/mgba/tree/0.10.5
Additional license notices are provided under mgba/res/licenses after preparing the upstream source.

This build backports GBA VRAM reset (39bb4cf) and DMA count latching (01300f9 and 9979cf8) from upstream mGBA to 0.10.5. See mgba-0.10.5.patch for the adapted changes.

The interface uses the Silkscreen font under SIL Open Font License 1.1. See src/main/res/raw/silkscreen_license.txt.
