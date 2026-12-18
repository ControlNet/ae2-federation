# Federation screens use a fixed GUI scale (2026-09-28)

## Problem

- The workspace is laid out for 640x400 GUI units (`FederationDomainPolicyMenu`, preferred size).
- At the test window, 1600x960 with option scale 3, only 533x320 units exist. The layout was compressed and every
  element was drawn 1.5x larger than designed.
- A player's GUI scale option therefore changed how the design looked.

## How other mods do it

- GuideME, the guidebook library AE2 bundles (`guideme.internal.screen.IndepentScaleScreen`), scales the pose.
  - It computes an effective scale and divides every mouse coordinate by it.
  - It wraps `GuiGraphics` (`ScaledGuiGraphics`), because scissor boxes are in unscaled screen pixels.
  - `DocumentScreen.calculateEffectiveScale` moves GUI scales 1 and 3 up to 2 and 4 so the unifont stays crisp.
- A pose-scaled screen would break LDLib2's UI test driver. The driver sends element bounds, which are UI
  coordinates, straight into `Screen.mouseMoved/mouseClicked`.

## What we do

- `client/FederationGuiScale` switches the window's own GUI scale while a Federation screen is shown.
  - `ScreenEvent.Opening` sets it before the screen initialises.
  - `RenderFrameEvent.Pre` re-applies it every frame while a Federation screen is shown, because vanilla resets it on
    resize. The option's scale is restored once when another screen, or no screen, replaces a Federation screen; other
    screens are then left alone (see "Other mods' scales" below).
- A screen counts as a Federation screen when its `ModularUIContainerScreen` menu's `modularUI` implements
  `FederationGuiScale.Fixed`.
  - The holder builds a local `FederationModularUI` class. A local class cannot use captured locals in `super(...)`,
    so they are passed in as constructor arguments.
- `client/policy/FixedGuiScale.forFramebuffer(w, h)` is the largest integer scale whose logical viewport is at
  least 640x380. The fallback is 1. Sample results:
  - 1600x960 → 2
  - 1920x1080 → 2
  - 2560x1440 → 3
  - 3840x2160 → 5
  - 1366x768 → 2
- Mouse, tooltips, scissor, LDLib2 surfaces and the test driver all keep working, because the whole GUI coordinate
  space changes consistently.

## Tests

- T33/T15 evidence records `guiScale` as the player's option and `effectiveGuiScale` as the window's scale.
- The T33 verifier requires option scales {2,3,4} to have been exercised, and the effective scale to be {2} at
  1600x960.
- The narrow-layout checks resize the window to 320x240 physical pixels (scale 1), not 960x720 or 1280x960 with
  scale 3 or 4.

## Environment note

- T34 can fail with "server did not stop cleanly" when the VM disk stalls. `IOWorker-chunk` then sits in `pwrite`,
  and `/proc/pressure/io` shows about 20% full. This happens on the committed baseline too, so rerun once the disk
  recovers.

## Workspace size (2026-09-28, later)

- The workspace used to stop at 640x400 GUI units. At 1600x960 (scale 2, an 800x480 viewport) it therefore filled
  only about 77% x 83% of the screen.
- `client/policy/WorkspaceSize.fit(screenW, screenH, maxW, maxH)` now fills the viewport less an 8-unit margin on
  each side (4 when the viewport is at most 640x380), up to a maximum.
  - The workspace's maximum is 1024x640.
  - The Endpoint (440x280) and Bridge diagnostic (360x160) dialogs pass their own old sizes as the maximum, so they
    stay dialogs.
  - Sample results: 800x480 → 784x464, 960x540 → 944x524, 320x240 → 312x232.
- The topology graph now fits again when its viewport size changes. Before this, it only fitted once after
  opening, so shrinking the window left the cards outside the visible area. The narrow-layout tests caught this:
  a card click missed.

## Other mods' scales (2026-12-17, issue #11)

- Up to 0.0.9 the frame hook held every screen at the option's scale and called `screen.resize()` when it differed.
  FancyMenu sets a layout's `setscale` in its screen init and rebuilds its layout around `Minecraft.resizeDisplay`, not
  around `Screen.resize`. Our direct call therefore brought the vanilla title screen widgets back over its layout.
- It shows only when the player's scale differs from the layout's. ATM10 sets the option to 2 on first start
  (`default_gui_scale` in `config/fancymenu/options.txt`) and its title screen uses 2 as well, so a fresh install looks
  fine until the player picks another scale.
- Now only Federation screens are held. UI scenario `ui.other-screen-scale` covers it:
  `xvfb-run ./gradlew :neoforge-1.21.1:runUiTestClient -PfederationUiSelection=ui.other-screen-scale
  -PfederationUiOutputDir=<absolute dir>`.
- Checked in game with FancyMenu 3.11.1 and ATM10's `config/fancymenu`, window resized both ways:
  `build/gui-scale-issue-11-check/before-after.png`.
