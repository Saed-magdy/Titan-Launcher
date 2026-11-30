# AGENTS.md — Titan Launcher Engineering Rules

These rules are mandatory for every new file, layout, view and behaviour.
They describe the car head unit this launcher runs on, not a generic phone.

## 1. Reserved Climate Bar — 200 physical px

- The bottom **200 physical pixels (px, NOT dp)** of the screen are reserved for
  the car's native Climate Control Bar. The launcher must never draw an
  interactive element there.
- Single source of truth:
  ```java
  // CockpitLayout.java
  public static final int RESERVED_BOTTOM_PX = 200;
  ```
  Never hardcode `200` anywhere else. Always use
  `CockpitLayout.RESERVED_BOTTOM_PX`, `CockpitLayout.contentBottom(h)` or
  `CockpitLayout.gridBottom(h, density)`.
- Grid geometry:
  `gridBottom = viewHeight - RESERVED_BOTTOM_PX - 12 * scale` (12px safety gap).
  Recompute on every `onSizeChanged`; never hardcode 960x1080 cell sizes.
- Every page, grid, floating button, page indicator, page-manager bar, toast,
  undo bar, modal, dialog and popup must end fully above
  `viewHeight - RESERVED_BOTTOM_PX`.
- Dialogs / popups:
  - window height <= `screenHeight - RESERVED_BOTTOM_PX`;
  - bottom margin >= `RESERVED_BOTTOM_PX + 12px`.
- Drag / resize: clamp the item's bottom edge to the grid bottom. No widget,
  icon or folder may enter the reserved band.
- Edge swipe: the bottom 200px are excluded from the edge-swipe strips.

### WebView main page — do not double-pad

The main 3D page is a full-height WebView. Its CSS already keeps all interactive
content above `y = 876` on a 1080px screen (204px free at the bottom).
Therefore:

- **The native WebView container must keep `paddingBottom = 0`.**
- Native passes the reserved height to JS:
  `window.setReservedBottomCss(cssPx)` where `cssPx = 200 / viewportScale`.
- JS stores it in the CSS variable `--reserved-bottom`.
- Only **new** in-WebView modals use `bottom: var(--reserved-bottom)` or
  `padding-bottom: var(--reserved-bottom)`.
- Never add 200px both in native and in CSS.

## 2. Target environment

- Portrait car screen, base design canvas 960 x 1080.
- Android 8.1 (API 27), 3 GB RAM.
- Build: `javac` against `android.jar` only, then `dx`.
- No androidx, no support libraries, no external UI libraries.
- Do not use APIs newer than API 27.
- Do not use lambdas or other `invokedynamic` features: `dx` cannot desugar
  them. Use anonymous inner classes.
- Prefer lightweight platform views: `ListView`, `GridLayout`, `Canvas`,
  `Scroller`, `VelocityTracker`, `LruCache`.

## 3. Design — Blackish Minimalism

- Backgrounds `#000000` / `#0A0A0A`, cards `#121212`, borders `#2A2A2A`,
  corners 16px, text `#E0E0E0`, secondary text `#9E9E9E`, accent `#4DB6AC`,
  danger `#E57373`.
- Large touch targets: >= 48dp, preferably 56dp. Delete/add controls must be
  clearly visible and easy to hit while driving.
- No heavy shadows, blur or continuous animations. Keep redraw and allocations
  minimal.
- App/folder labels: single line, ellipsize END, `#E0E0E0`, readable on the
  dark background.

## 4. Cockpit pages

- Page 0 is the 3D WebView (`CockpitPager.TYPE_MAIN_3D`) and cannot be deleted.
- Pages 1..N are native widget/app pages (`TYPE_WIDGET`), max 5 total.
- Page order and `home_page_index` / `home_page_id` are persisted in
  `shine_widgets_v1`.
- The 3D loop is frozen based on the **page type**, never on the page index:
  `window.setCockpitPaused(type != TYPE_MAIN_3D)`.
- Deleting a page deletes its hosted widgets and renumbers the remaining items.

## 5. Verification

- Every new bottom-anchored UI must be checked against the 200px rule.
- Build with `build_apk.ps1`; verify no compile errors.
- Test on API 27 portrait before release.
