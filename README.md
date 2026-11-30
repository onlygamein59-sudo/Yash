## v8.8.1 - Cleaner gizmos
- Removed leftover Local/Global axis code (axes are cleanly world-aligned).
- Smoother transform gizmos: softer axis fade, refined shaft/tip proportions, larger touch targets, improved rotate-ring highlight, more stable screen-space size while orbiting.

## v8.8.0 - Performance + Multi-select power
- **Higher ceilings**: High-tier devices now support up to ~180k particles, deeper undo (90 steps / 200 MB budget), higher pixel ratio. Mid and Low tiers also raised modestly. Object limit is now tier-aware (220 / 350 / 450).
- **Multi-select tools**: Align (X/Y/Z · Min / Center / Max), Distribute along an axis, Select Hierarchy, Select Similar Type, Average Positions.
- **Performance HUD**: View sheet → Stats HUD toggle. Shows live FPS, object count, active particles, device tier and resolution scale.
- **Smoother adaptive quality**: Faster response when the phone is under load; recovers quality more aggressively when free.
- **Smarter random testing**: Built-in `__w7test` now exercises the new multi-select tools.

## Android version support
- **Minimum**: Android 5.0 (API 21 / Lollipop)
- **Target / Compile**: Android 17 (API 37)
- Runs on every Android version from 5.0 up to the latest.
- Device performance profile (Low / Mid / High) is chosen automatically from RAM, GPU and Android version.


## v8.7.0 - Safe delete
- Deleting a project (Home screen) or a saved render now opens a confirmation popup with a random 4-digit number. The item is only deleted when you type the same number and press Delete. A wrong number deletes nothing and shows a new number; Cancel, tapping outside, or the Android Back button close the popup safely.

## v8.6.0 - Works on every Android phone
- **Automatic device profile**: the app reads the phone's RAM / Android version / GPU and picks Low, Mid or High defaults (render resolution, shadow size, particle limit, undo depth, video JPEG quality, anti-aliasing). Low-end phones get lighter settings; nothing is removed. Test any level on any phone by opening the page with `?tier=0`, `?tier=1` or `?tier=2`.
- **Smoother editing**: autosave no longer freezes the app after every change (it is saved once, 0.7 s later and instantly when you leave the app); the scene is serialised once, not twice.
- **Undo memory budget** per device level, so big scenes can't run a phone out of memory. A "storage full" warning appears instead of silently not saving.
- **Android hardening**: the app restarts cleanly if Android kills the graphics process, drops caches when the phone is low on memory, requests a large heap, hardware layer, no overscroll glow.
- **Video encoder**: automatic fallback format for phones that reject colour-standard/bitrate hints; bitrate limited to a safe range.

## v8.5.1 - Render fix
- Fixed sheared/streaky MP4 renders with a green strip at the bottom (seen at 480p = 854x480). The phone's video encoder needs width and height in multiples of 16; render sizes are now rounded to 16 (480p renders at 848x480, 1080p at 1920x1088) in both the app and the native encoder.

## v8.5.0 - Unlimited values
- **Every slider/number is unlimited**: type any number (positive or negative, up to +-1,000,000,000,000) in the box, or slide to either end of a slider and HOLD - the range keeps growing for as long as you hold.
- **Particles**: emission rate, max particles and size are no longer clamped or rewritten (v8.4.2 forced size 12 / rate 400 / count 3000). Your numbers are kept exactly.
- **Particle engine rebuilt for speed**: typed-array pool (no per-particle objects), screen-overdraw budget, automatic frame-rate governor (shows fewer/lighter particles when the phone is slow, restores them when fast). A 5000-count / 100-rate sun costs ~0.1 ms per frame to simulate.
- Gizmo size no longer limited to 0.5-2.
- Settings that are structural counts (array copies, segments, subdivision levels, loop cuts, cloth resolution, rope segments, split-video seconds) keep a safe limit because huge values would freeze the phone; the box tells you what it was set to.

## v8.4.2 - Particle performance
- Clamp particle size (max 12), rate (400), count (3000)
- Large sizes auto-reduce particle budget
- Shader clamps point size to 256px
- Prevents GPU freeze from size=100 + 5000 particles

## v8.4 - Camera DoF, Visible Lights, Particles, Cloth, Rope, Edit Segments
- **Camera**: Focus distance, aperture, focal length, blur, DoF quality, auto-focus, tap-to-focus
- **Light**: Visible beam, haze, vibrancy, soft edge, falloff curve
- **Edit**: Primitive segments X/Y/Z, non-destructive subdivision levels, crease/auto-smooth angles
- **Particles**: Full sheet — Sand, Water, Custom + existing presets; friction, viscosity, collision, bounce
- **Cloth**: Resolution, stretch/bend/shear, wind, pinning, solver iterations (spring-grid sim)
- **Rope**: Segments, length, rope/cable/chain mode, anchors, stiffness (constraint chain sim)

# Works7 APK project

Wraps `app/src/main/assets/works7.html` in an Android app (works fully offline).

Saving (native, like PolyX3D):
- Videos  -> Movies/Works7   (shows in Gallery)
- Photos  -> Pictures/Works7 (shows in Gallery)
- ZIP / project files -> Download/Works7
- "Show file in folder" opens the Files app at that folder (if the phone has one that supports it).

Works on Android 5 and newer. Android 6-9 asks for storage permission once (needed to save into Movies/Pictures).

## Build the APK from your phone (Spck + GitHub)
1. Create a free GitHub account, then a new EMPTY repository (name it e.g. works7).
2. In Spck Editor: open this folder as a project (Git > Clone/Init), add the GitHub remote,
   commit everything (include the hidden `.github` folder) and push to the `main` branch.
3. On github.com open the repo > Actions > "Build APK". It starts by itself after the push (about 3-5 minutes).
4. Open the finished run > Artifacts > Works7-APK. Download, unzip, install `app-debug.apk`.

To update the app later: edit `app/src/main/assets/works7.html` in Spck, commit, push. GitHub builds a new APK.
If the build fails, open the failed run, copy the red error text and send it to Claude.


## v8.3 - Modeling, Material, Rig
- **Material**: Metallic, Emission/Glow + color, Opacity, per-object shading style, texture tile, double-sided
- **Edit tools**: Smooth vertices, Center geometry, Origin to geometry, Solidify shell, Select linked, Grow/Shrink selection
- **Rig tab complete (basic FK)**: Add Bone, Bind (parent meshes to bone), Pose sheet, Reset pose, bone helpers, gizmo works in Rig mode
- Stress harness (`?test=1`) included for regression

## v8.2 - Fixes
- Artificial sky colors more distinct by time of day + toast feedback
- HDRI import creates texture + clearer feedback (background reference)
- Multi-select: highlights all selected, Objects badge shows count, list click supports multi, Duplicate / Reset / Drop / Random color work on all selected
- Removed Local / Global axes toggle (always Global)
- Selection outline draws for every multi-selected object

## v8.1 - Pivot, Multi-select, Day/Night sky
- **Pivot point**: Every object has a pivot (Transform sheet). Edit Pivot mode lets you move the pivot with the gizmo; the object stays in place. Reset / Center pivot buttons.
- **Multi selection**: Tools sheet → Selection mode: Single / Multi (tap to add/remove) / Rect (hold+drag planned).
- **Scene → Artificial sky (simple SDRI)**: Toggle + Time of day slider (0–24 h). Changes background mood for day / night / sunrise / sunset.
- **Import HDRI**: Scene sheet → Import HDRI image (stores reference, simple background mood).

## Version 2.0 features
1. Tools sheet (Model tab > Tools): Duplicate, Rename, Reset transform, Drop to ground, Focus camera, Random color
2. Array copies (1-20 copies with an offset)
3. Select Previous / Next / None
4. Isolate selected + Show all
5. Camera quick views: Front, Back, Left, Right, Top, Bottom, Iso
6. Snap to grid (position 0.25, rotation 15 degrees, scale 0.1)
7. Render settings are remembered between sessions
8. Android back button: closes sheets, goes Home, press twice to exit
9. "Open in Gallery / viewer" button after saving
10. Fixed signing key: new builds install over the old app and keep your projects
(Plus earlier: native Gallery saving, Show file in folder, 16:9 camera frame, PNG frames ZIP, smoother video pacing.)

## Version 3.0 (big update)
File formats (Model tab > Import > Choose file):
- 3D: GLB, glTF (also with separate .bin inside a ZIP), OBJ (+MTL color when in a ZIP), STL (ASCII + binary), PLY (ASCII + binary), OFF, DAE (Collada), 3MF
- ZIP: Works7 projects (also compressed ZIPs), or a ZIP containing one or more models
- Project files: .project, .json, .w7 (Home > Open)
- Images and videos (PNG, JPG, WEBP, GIF, BMP, MP4, WEBM, MOV ...)
- Not supported: FBX, Blend, Max, Maya, C4D (export as GLB first). Draco/Meshopt-compressed GLB shows a clear message.
- STL/PLY/OFF/3MF/DAE files from CAD are Z-up: they are stood upright automatically (toggle in Import).

Gizmos: arrows with cone tips, plane handles (move on two axes), center handle (move freely / uniform scale), active handle highlight, stays the same size on screen, bigger touch area.
View: tap "View" to open the View menu: Focus selected, Frame all, Reset, Front/Back/Left/Right/Top/Bottom/Iso, field of view, orbit speed, turntable auto-rotate. Camera moves are smooth. Double-tap an object to focus, double-tap empty space to frame all. Zoom range is much larger.
Tools: Rotate 90 degrees X/Y/Z added.

## v2.1 - smooth video render
Video render is now offline and frame-by-frame: each frame is rendered (as slow as the scene needs),
sent to a native H.264 encoder (MediaCodec) and stamped at exactly frame/fps, then written to a real MP4.
Heavy scenes only make rendering take longer; the finished video stays smooth. Output goes to Movies/Works7.

## v2.2 - modeling tools + better gizmo
Edit menu: Cut (plane), Loop cut (with preview and multiple loops), Bevel, Subdivide edges, Inset, Flip normals,
Subdivide / Smooth subdivide, Merge by distance, Mirror X/Y/Z, Scale and Rotate selection.
Gizmo: Global/Local axes toggle, size slider, snap step, live snapping, axes fade when facing the camera,
guide line and live value readout while dragging, larger touch areas.

## v2.3 - MP4 first, higher limits, stability
MP4 is the main video format (native offline encoder; browsers prefer MP4 too). New limits: 4K, 120 fps,
render range up to 1 hour, Frames ZIP up to 50000 frames, array copies up to 100.
Weld/mirror now remove duplicate faces. Tested: all tools on all shapes, PNG/ZIP/video render, no crashes.

## v2.4 - MP4 only
WebM output removed. Video is always MP4.

## v2.5 - keyframe anything
Animate dock: Props. Key color, roughness, visibility, texture tiling, light/camera/emitter/media settings and scene background. The + Key button keys all properties of the selected object.
