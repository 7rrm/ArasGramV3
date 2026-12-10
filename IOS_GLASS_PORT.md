# Android adaptation of the open Telegram-iOS panel material

Reference pinned for this change: TelegramMessenger/Telegram-iOS commit `4334a025cfdfcbf10ed5d98d5f07914797e7c19f`.

Source files:
- `submodules/TelegramUI/Components/GlassBackgroundComponent/Sources/LegacyGlassView.swift`: normal-panel CAColorMatrix and blur-radius parameter.
- `submodules/TelegramUI/Components/GlassBackgroundComponent/Sources/GlassBackgroundComponent.swift`: fallback `.panel` fill, border width/color rules and shadow alpha; title selects `.panel` via ChatTitleView.

This is a modified Android adaptation of material values and filter ordering from Telegram's published source. It is not Apple software, is not affiliated with Apple or Telegram, and does not include Apple's private UIGlassEffect implementation.

## What is adapted

- Normal-panel 4x5 color matrix, including normalized CA offsets converted to Android's 0..255 offsets.
- Matrix **before** the panel blur, without applying Android saturation(3) a second time.
- The open fallback's radius parameter of 2 mapped from iOS points to Android dp, then to the existing capture grid. Core Animation and Android kernels/downsampling differ; this is not a pixel-equivalence assertion.
- Dark panel: 11% gray at 85% alpha. Light panel: white at 70% alpha. These are fallback **material fills**, not the tiny additive native UIGlassEffect tint values.
- Fallback even-rim parameter: 0.8dp, white at 15% alpha in dark mode and 60% in light mode; fallback shadow alpha 4%. Existing Android shadow geometry and custom rims remain.
- Shared material is applied to liquid-glass consumers, not just the title. Local dark-surface providers take precedence over app-wide appearance where supplied.

## Android integration and boundaries

`DownscaleScrollableNoiseSuppressor` (ChatActivity) adds a separate panel branch from the existing capture; its frosted and no-saturation consumers keep their old sources. The new branch shares scroll offsets and the existing 4x grid.

`GlassCaptureSourceCanvas` (simple-glass screens) captures content once and branches into a liquid-panel source and the original legacy/frosted sources. The normal blur/filtered branches retain their previous matrix, radius and source ordering; capture downsample settings are not changed. Matrix effects are cached per position/settings/downsample, not allocated every frame.

Android API 33+ retains the existing RuntimeShader/Snell lens for both plain and arrow shapes. That lens is an Android approximation, **not a port of Apple's native refraction**. No proprietary native refraction source is available in the referenced iOS code. The published legacy panel fallback does not supply equivalent native refraction either. Decorative LiquidGlassShapes shaders are unrelated to the chat title and were deliberately not substituted.

API 31-32 retains the existing frosted RenderEffect path; earlier Android retains existing fallbacks. Effects are not forced on when their settings are off. No changes to video/image decoding, FPS, media quality, workflows, caches, preflight or dev branch.

## Verification required

Compile/unit/static checks are not on-device GPU validation or a claim of matching an installed iPhone app. Compare light/dark panels, every chat glass control, scrolling/high-contrast backgrounds, setting toggles, local dark profiles, arrows/popups, API 31/32 and 33+, and check frame timing/device crashes. No performance improvement or exact visual parity is claimed.

## v265 device-feedback tuning (not iOS source constants)

The user found v264 dark panels too milky and light controls/folder tabs invisible against white. The material fill now uses 3% gray/78% alpha in dark mode, and 97% gray/72% alpha in light mode. Dark rims are white/12%; light rims are black/14% instead of white-on-white. A small 3dp-radius, 1dp-offset black separation shadow uses 8% alpha in dark mode and 12% in light mode. These are Android approximation parameters requiring device verification, not measured visual parity or native UIKit values. Blur parameters, color matrix, refraction shaders, sampling and media paths are unchanged from v264. Applied through the shared liquid material including the dialogs folder-tabs provider; no settings auto-enabled.
